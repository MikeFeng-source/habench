#!/usr/bin/env python3
"""Fail if staged (or tree) content looks like lab secrets / credentials.

Used by:
  - scripts/git-hooks/pre-commit  (staged files only)
  - scripts/ci-gate.sh            (--all, tracked tree)

Does **not** treat lab inventory IPs (10.110.105.x) as secrets.

Usage:
  python3 scripts/ci/check_no_secrets.py            # staged files (pre-commit)
  python3 scripts/ci/check_no_secrets.py --all      # tracked files
  python3 scripts/ci/check_no_secrets.py --self-test
"""

from __future__ import annotations

import argparse
import re
import subprocess
import sys
from pathlib import Path
from typing import Iterable, List, Optional, Sequence, Tuple

ROOT = Path(__file__).resolve().parents[2]

# Paths that must never enter the index (basename or suffix match).
BLOCKED_PATH_RES = [
    re.compile(r"(^|/)\.env$"),
    re.compile(r"(^|/)\.env\.lab$"),
    re.compile(r"(^|/)config/lab\.env$"),
    re.compile(r"(^|/)generated/local(/|$)"),
    re.compile(r"influx-admin-token\.txt$"),
    # Local overrides only (not props.*.local.example templates).
    re.compile(r"(^|/)src/main/resources/props\.[^/]+\.local$"),
    re.compile(r"(^|/)[^/]*\.pem$"),
    re.compile(r"(^|/)id_rsa$"),
    re.compile(r"(^|/)id_ed25519$"),
]

# Content patterns → (name, regex, optional allow-line regex).
CONTENT_RULES: List[Tuple[str, re.Pattern[str], Optional[re.Pattern[str]]]] = [
    (
        "private-key",
        re.compile(
            r"-----BEGIN (?:RSA |OPENSSH |EC |DSA |ENCRYPTED )?PRIVATE KEY-----"
        ),
        None,
    ),
    (
        "influx-apiv3-token",
        re.compile(r"\bapiv3_[A-Za-z0-9_\-]{20,}\b"),
        None,
    ),
    (
        "aws-access-key",
        re.compile(r"\bAKIA[0-9A-Z]{16}\b"),
        None,
    ),
    (
        "github-pat",
        re.compile(r"\b(?:ghp_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,})\b"),
        None,
    ),
    (
        "slack-token",
        re.compile(r"\bxox[baprs]-[A-Za-z0-9-]{10,}\b"),
        None,
    ),
    # Known previously leaked OceanBase lab password (canary; split so this file is clean).
    (
        "oceanbase-lab-password-canary",
        re.compile(r"WUcSTSzwKapJv2" + r"GaGxZZ"),
        None,
    ),
]

# password: / password= assignments — only inspect RHS literals.
# Word-boundary keys; only horizontal space after '=' so blank password= + next line
# (e.g. uiEnabled=false) is not treated as the value.
PASSWORD_ASSIGN = re.compile(
    r"(?i)(?<![A-Za-z0-9_])(?:password|passwd|pwd|secret|api[_-]?key)"
    r"(?![A-Za-z0-9_])[ \t]*[:=][ \t]*"
    r"(?:['\"]([^'\"]*)['\"]|([^\s#'\"=]+))"
)

# Common non-secret defaults / placeholders (exact match after strip).
PASSWORD_ALLOW = {
    "",
    "postgres",
    "root",
    "taosdata",
    "yugabyte",
    "smoke",
    "bench",
    "password",
    "changeme",
    "change_me",
    "replace_me",
    "your_password",
    "your-token",
    "<password>",
    "<token>",
    "hab_ob_password",
    "hab_influx_token",
    "ob_pass",
    "influx_token",
}


def _normalize_rhs(raw: str) -> str:
    return raw.strip().strip("'\"").rstrip(";,")


def _is_code_rhs(raw: str) -> bool:
    s = _normalize_rhs(raw)
    if not s:
        return True
    if any(ch in s for ch in ("{", "}", "(", ")", " ", "\t")):
        return True
    if s.startswith("$"):
        return True
    # property / identifier paths: base.password, args.password, password
    if re.fullmatch(r"[A-Za-z_][A-Za-z0-9_.]*", s):
        return True
    return False


def _looks_like_secret_literal(raw: str) -> bool:
    s = _normalize_rhs(raw)
    if not s or s.lower() in PASSWORD_ALLOW:
        return False
    if s.startswith("apiv3_"):
        return True
    has_letter = any(c.isalpha() for c in s)
    has_digit = any(c.isdigit() for c in s)
    has_special = any(c in "_-+/=+." for c in s)
    if len(s) >= 16 and has_letter and (has_digit or has_special):
        return True
    if len(s) >= 12 and has_letter and has_digit and has_special:
        return True
    # Long opaque base64-ish blobs
    if len(s) >= 24 and re.fullmatch(r"[A-Za-z0-9+/=_\-]+", s):
        return True
    return False

SKIP_DIR_PARTS = {
    ".git",
    "target",
    "node_modules",
    "__pycache__",
    "dist",
    "build",
}


def git_output(args: Sequence[str]) -> str:
    return subprocess.check_output(["git", *args], cwd=ROOT, text=True)


def staged_paths() -> List[Path]:
    out = git_output(["diff", "--cached", "--name-only", "--diff-filter=ACMR"])
    paths: List[Path] = []
    for line in out.splitlines():
        line = line.strip()
        if not line:
            continue
        paths.append(ROOT / line)
    return paths


def tracked_paths() -> List[Path]:
    out = git_output(["ls-files", "-z"])
    paths: List[Path] = []
    for line in out.split("\0"):
        if not line:
            continue
        paths.append(ROOT / line)
    return paths


def is_skipped_path(path: Path) -> bool:
    try:
        rel = path.resolve().relative_to(ROOT.resolve()).as_posix()
    except ValueError:
        rel = path.as_posix()
    parts = set(Path(rel).parts)
    if parts & SKIP_DIR_PARTS:
        return True
    # Checker / docs may mention patterns; never treat them as findings.
    if rel in {
        "scripts/ci/check_no_secrets.py",
        "config/lab.env.example",
        "scripts/lab/inject-lab-secrets.py",
        "scripts/lab/README.md",
    }:
        return True
    return False


def blocked_path(rel: str) -> Optional[str]:
    for rx in BLOCKED_PATH_RES:
        if rx.search(rel):
            return rx.pattern
    return None


def read_text(path: Path) -> Optional[str]:
    try:
        data = path.read_bytes()
    except OSError:
        return None
    if b"\0" in data[:8192]:
        return None
    try:
        return data.decode("utf-8")
    except UnicodeDecodeError:
        try:
            return data.decode("latin-1")
        except UnicodeDecodeError:
            return None


def scan_text(rel: str, text: str) -> List[str]:
    hits: List[str] = []
    for name, rx, allow in CONTENT_RULES:
        for m in rx.finditer(text):
            line_start = text.rfind("\n", 0, m.start()) + 1
            line_end = text.find("\n", m.end())
            if line_end < 0:
                line_end = len(text)
            line = text[line_start:line_end]
            if allow and allow.search(line):
                continue
            lineno = text.count("\n", 0, m.start()) + 1
            hits.append(f"{rel}:{lineno}: {name}")
    for m in PASSWORD_ASSIGN.finditer(text):
        raw = m.group(1) if m.group(1) is not None else (m.group(2) or "")
        if _is_code_rhs(raw):
            continue
        if not _looks_like_secret_literal(raw):
            continue
        lineno = text.count("\n", 0, m.start()) + 1
        hits.append(f"{rel}:{lineno}: password-like-assignment")
    return hits


def scan_paths(paths: Iterable[Path], *, enforce_secret_dirs: bool) -> List[str]:
    hits: List[str] = []
    for path in paths:
        if not path.is_file():
            continue
        if is_skipped_path(path):
            continue
        try:
            rel = path.resolve().relative_to(ROOT.resolve()).as_posix()
        except ValueError:
            rel = str(path)
        # generated/local is gitignored; never commit. Fail only when staged.
        if rel == "generated/local" or rel.startswith("generated/local/"):
            if enforce_secret_dirs:
                hits.append(f"{rel}: blocked path (generated/local is gitignored)")
            continue
        blocked = blocked_path(rel)
        if blocked:
            hits.append(f"{rel}: blocked path ({blocked})")
            continue
        text = read_text(path)
        if text is None:
            continue
        hits.extend(scan_text(rel, text))
    return hits


def self_test() -> int:
    # Assemble canary at runtime so this source file stays free of the literal.
    ob_canary = "WUcSTSzwKapJv2" + "GaGxZZ"
    sample_bad = f"password: {ob_canary}\napiv3_" + ("A" * 40) + "\n"
    sample_ok = (
        'password: postgres\n'
        'password: ""\n'
        "password=\n"
        "uiEnabled=false\n"
        "HAB_OB_PASSWORD=\n"
        "INFLUX_TOKEN=\n"
        "token: Optional[str] = None\n"
        'f"  password: {yaml_quote(password)}"\n'
        "this.password = password;\n"
    )
    bad_hits = scan_text("tmp/bad.yaml", sample_bad)
    ok_hits = scan_text("tmp/ok.yaml", sample_ok)
    if not bad_hits:
        print("SELF-TEST FAIL: expected hits on canary secrets", file=sys.stderr)
        return 1
    if ok_hits:
        print(f"SELF-TEST FAIL: false positives: {ok_hits}", file=sys.stderr)
        return 1
    if blocked_path("config/lab.env") is None:
        print("SELF-TEST FAIL: lab.env should be blocked", file=sys.stderr)
        return 1
    if blocked_path("src/main/resources/props.postgresql.local.example") is not None:
        print("SELF-TEST FAIL: props.*.local.example should not be blocked", file=sys.stderr)
        return 1
    print("check_no_secrets self-test: PASS")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument(
        "--all",
        action="store_true",
        help="Scan all git-tracked files (CI). Default: staged files only.",
    )
    ap.add_argument("--self-test", action="store_true", help="Run built-in regression checks")
    args = ap.parse_args()
    if args.self_test:
        return self_test()

    try:
        paths = tracked_paths() if args.all else staged_paths()
    except subprocess.CalledProcessError as e:
        print(f"ERROR: git failed: {e}", file=sys.stderr)
        return 2

    if not args.all and not paths:
        print("check_no_secrets: no staged files")
        return 0

    hits = scan_paths(paths, enforce_secret_dirs=not args.all)
    if hits:
        print("ERROR: potential secrets detected:", file=sys.stderr)
        for h in hits[:50]:
            print(f"  {h}", file=sys.stderr)
        if len(hits) > 50:
            print(f"  ... +{len(hits) - 50} more", file=sys.stderr)
        print(
            "Use config/lab.env (gitignored) or env vars; see config/lab.env.example.",
            file=sys.stderr,
        )
        return 1
    scope = "tracked tree" if args.all else f"{len(paths)} staged file(s)"
    print(f"check_no_secrets: PASS ({scope})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
