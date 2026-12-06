#!/usr/bin/env python3
"""Fill empty OceanBase / Influx passwords in experiment YAML from config/lab.env.

Writes to a *local* output path (default under generated/local/) so secrets are
not committed. Tracked templates stay password: "".

Usage:
  cp config/lab.env.example config/lab.env   # edit secrets
  python3 scripts/lab/inject-lab-secrets.py \\
    generated/compare/sysbench-ha-smoke/sysbench-oceanbase-ha-smoke-3m.yaml

  # directory of yaml:
  python3 scripts/lab/inject-lab-secrets.py generated/compare/a8-ha-1h/
"""
from __future__ import annotations

import argparse
import os
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def load_lab_env() -> None:
    for candidate in (
        os.environ.get("LAB_ENV_FILE", "").strip(),
        str(ROOT / "config" / "lab.env"),
        str(ROOT / ".env.lab"),
    ):
        if not candidate:
            continue
        path = Path(candidate)
        if not path.is_file():
            continue
        for line in path.read_text(encoding="utf-8").splitlines():
            s = line.strip()
            if not s or s.startswith("#") or "=" not in s:
                continue
            k, v = s.split("=", 1)
            k, v = k.strip(), v.strip().strip("'").strip('"')
            if k and k not in os.environ:
                os.environ[k] = v
        return


def yaml_quote(value: str) -> str:
    if value == "":
        return '""'
    if re.search(r'[:#{}\[\],&*?|!>\'"%@`\\]', value) or " " in value:
        return '"' + value.replace("\\", "\\\\").replace('"', '\\"') + '"'
    return value


def inject_text(text: str, *, ob: str, influx: str) -> str:
    out = text
    if ob:
        # Only replace empty password fields (avoid clobbering other empty passwords
        # globally: prefer lines after root@sys / within oceanbase files — caller filters).
        out = re.sub(
            r"(?m)^(\s*password:\s*)(\"\"|'')?\s*$",
            lambda m: m.group(1) + yaml_quote(ob),
            out,
            count=0,
        )
    if influx and "apiv3_" not in out:
        # Influx connection blocks often have empty user + empty password
        out = re.sub(
            r"(?m)^((\s*)password:\s*)(\"\"|'')?\s*$",
            lambda m: m.group(1) + yaml_quote(influx),
            out,
            count=3,
        )
    return out


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("paths", nargs="+", help="YAML file(s) or directories")
    ap.add_argument(
        "--out-dir",
        default=str(ROOT / "generated" / "local"),
        help="Write injected copies here (gitignored recommended)",
    )
    ap.add_argument(
        "--in-place",
        action="store_true",
        help="Overwrite inputs (dangerous; do not commit results)",
    )
    args = ap.parse_args()
    load_lab_env()
    ob = (os.environ.get("HAB_OB_PASSWORD") or os.environ.get("OB_PASS") or "").strip()
    influx = (
        os.environ.get("HAB_INFLUX_TOKEN") or os.environ.get("INFLUX_TOKEN") or ""
    ).strip()
    if not ob and not influx:
        print(
            "ERROR: no HAB_OB_PASSWORD / HAB_INFLUX_TOKEN in env or config/lab.env",
            file=sys.stderr,
        )
        return 2

    out_root = Path(args.out_dir)
    files: list[Path] = []
    for raw in args.paths:
        p = Path(raw)
        if p.is_dir():
            files.extend(sorted(p.rglob("*.yaml")))
            files.extend(sorted(p.rglob("*.yml")))
        elif p.is_file():
            files.append(p)
        else:
            print(f"skip missing {p}", file=sys.stderr)

    wrote = 0
    for src in files:
        text = src.read_text(encoding="utf-8")
        name = src.name.lower()
        use_ob = ob and ("oceanbase" in name or "oceanbase" in text.lower())
        use_influx = influx and ("influx" in name or "8181" in text)
        if not use_ob and not use_influx:
            continue
        new = inject_text(text, ob=ob if use_ob else "", influx=influx if use_influx else "")
        if new == text:
            continue
        if args.in_place:
            dest = src
        else:
            rel = src.resolve().relative_to(ROOT) if src.resolve().is_relative_to(ROOT) else Path(src.name)
            dest = out_root / rel
            dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_text(new, encoding="utf-8")
        print(dest)
        wrote += 1
    if wrote == 0:
        print("no files updated", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
