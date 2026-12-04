#!/usr/bin/env python3
"""Export habench report dirs to evidence.json (dbaMode / dbench ingest).

Usage:
  export_evidence.py /path/to/generated/reports/<experimentId>
  export_evidence.py --inputs dir1,dir2 -o bundle.json
  export_evidence.py --compare /path/to/compare-dir   # all input report dirs from compare.json

If evidence.json exists it is validated/refreshed; otherwise rebuilt from current.json sidecars.
"""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path
from typing import List, Optional

_SCRIPT_DIR = Path(__file__).resolve().parent
if str(_SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(_SCRIPT_DIR))

from evidence_export import (  # noqa: E402
    build_evidence,
    load_evidence_from_report_dir,
    rebuild_evidence_from_report_dir,
    write_evidence_file,
)


def find_repo_root(start: Path) -> Optional[Path]:
    for cand in [start, *start.parents]:
        if (cand / "pom.xml").is_file():
            return cand
    return None


def export_one(report_dir: Path, repo_root: Optional[Path], force: bool) -> dict:
    report_dir = report_dir.expanduser().resolve()
    if not report_dir.is_dir():
        raise SystemExit(f"not a directory: {report_dir}")

    out_path = report_dir / "evidence.json"
    if not force and out_path.is_file():
        existing = json.loads(out_path.read_text(encoding="utf-8"))
        if existing.get("run_id"):
            return existing

    rebuilt = rebuild_evidence_from_report_dir(report_dir, repo_root)
    if rebuilt:
        write_evidence_file(out_path, rebuilt)
        print(f"wrote {out_path}", file=sys.stderr)
        return rebuilt

    raise SystemExit(f"cannot build evidence for {report_dir} (need current.json or report.json)")


def main(argv: Optional[List[str]] = None) -> int:
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("report_dir", nargs="?", help="Single experiment report directory")
    p.add_argument("--inputs", default="", help="Comma-separated report directories")
    p.add_argument(
        "--compare",
        default="",
        help="Compare output dir; reads compare.json rows[].report_dir",
    )
    p.add_argument("-o", "--out", default="", help="Optional bundle JSON (array of evidence)")
    p.add_argument("--force", action="store_true", help="Overwrite existing evidence.json")
    args = p.parse_args(argv)

    dirs: List[Path] = []
    if args.report_dir:
        dirs.append(Path(args.report_dir))
    if args.inputs:
        dirs.extend(Path(x.strip()) for x in args.inputs.split(",") if x.strip())
    if args.compare:
        cmp = Path(args.compare).expanduser().resolve()
        cj = cmp / "compare.json"
        if not cj.is_file():
            raise SystemExit(f"missing {cj}")
        data = json.loads(cj.read_text(encoding="utf-8"))
        for row in data.get("rows") or []:
            rd = row.get("report_dir") or row.get("dir")
            if rd:
                dirs.append(Path(rd))

    if not dirs:
        p.error("provide report_dir, --inputs, or --compare")

    repo_root = find_repo_root(Path.cwd())
    bundle = []
    for d in dirs:
        bundle.append(export_one(d, repo_root, args.force))

    if args.out:
        out = Path(args.out).expanduser().resolve()
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps(bundle, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        print(f"wrote bundle {out} ({len(bundle)} runs)", file=sys.stderr)

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
