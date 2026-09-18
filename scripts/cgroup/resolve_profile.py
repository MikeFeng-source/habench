#!/usr/bin/env python3
"""Resolve cgroup profile for a database from config/resource-profiles.yaml.

Prints shell-friendly KEY=value lines for sourcing in bash:
  HAB_CG_UNLIMITED=0|1
  HAB_CG_CPU_MAX=max|<quota_us>
  HAB_CG_MEMORY_MAX=max|<bytes>
  HAB_CG_PROFILE=<name>

CLI:
  resolve_profile.py --db kaiwudb [--profile NAME] [--cpu N] [--memory 8G]
"""

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path
from typing import Any, Dict, Optional


def repo_root() -> Path:
    return Path(__file__).resolve().parents[2]


def default_config_path() -> Path:
    import os

    env = os.environ.get("HAB_CGROUP_CONFIG", "").strip()
    if env:
        return Path(env)
    return repo_root() / "config" / "resource-profiles.yaml"


def load_yaml(path: Path) -> Dict[str, Any]:
    try:
        import yaml  # type: ignore
    except ImportError as exc:
        raise SystemExit(
            "PyYAML required: pip install pyyaml (or use repo venv)"
        ) from exc
    with path.open(encoding="utf-8") as f:
        return yaml.safe_load(f) or {}


def parse_memory_to_bytes(value: str) -> str:
    s = str(value).strip()
    if not s or s.lower() in ("max", "unlimited"):
        return "max"
    m = re.fullmatch(r"(\d+(?:\.\d+)?)\s*([KkMmGgTt])?[Ii]?[Bb]?", s)
    if not m:
        if s.isdigit():
            return s
        raise SystemExit(f"invalid memory size: {value!r}")
    num = float(m.group(1))
    unit = (m.group(2) or "").upper()
    mult = {
        "": 1,
        "K": 1024,
        "M": 1024**2,
        "G": 1024**3,
        "T": 1024**4,
    }.get(unit, 1)
    return str(int(num * mult))


def parse_cpu_to_quota(value: str) -> str:
    s = str(value).strip().lower()
    if not s or s in ("max", "unlimited", "0"):
        return "max"
    if " " in s:
        return s  # already quota period
    if s.isdigit():
        return str(int(s) * 100_000)
    raise SystemExit(f"invalid cpu_max: {value!r}")


def resolve(
    cfg: Dict[str, Any],
    db: str,
    profile: Optional[str],
    cpu: Optional[str],
    memory: Optional[str],
) -> Dict[str, str]:
    profiles: Dict[str, Any] = cfg.get("profiles") or {}
    db_defaults: Dict[str, str] = cfg.get("db_defaults") or {}

    name = (profile or "").strip()
    if not name:
        import os

        name = os.environ.get("HAB_CGROUP_PROFILE", "").strip()
    if not name:
        enabled = os.environ.get("HAB_CGROUP_ENABLED", "").strip().lower()
        if enabled in ("1", "true", "yes", "on"):
            name = "medium-16c32g"
        else:
            name = db_defaults.get(db, "unlimited")

    prof = profiles.get(name)
    if prof is None:
        raise SystemExit(f"unknown profile {name!r} for db {db!r}")

    cpu_raw = cpu if cpu is not None else prof.get("cpu_max", "max")
    mem_raw = memory if memory is not None else prof.get("memory_max", "max")

    cpu_max = parse_cpu_to_quota(str(cpu_raw))
    mem_max = parse_memory_to_bytes(str(mem_raw))
    unlimited = cpu_max == "max" and mem_max == "max"

    return {
        "HAB_CG_UNLIMITED": "1" if unlimited else "0",
        "HAB_CG_CPU_MAX": cpu_max,
        "HAB_CG_MEMORY_MAX": mem_max,
        "HAB_CG_PROFILE": name,
    }


def main(argv: Optional[list[str]] = None) -> int:
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--db", required=True, help="Database id (kaiwudb, tidb, ...)")
    p.add_argument("--profile", default="", help="Profile name from YAML")
    p.add_argument("--cpu", default="", help="Override CPU cores (integer)")
    p.add_argument("--memory", default="", help="Override memory (e.g. 8G)")
    p.add_argument(
        "--config",
        default="",
        help="Path to resource-profiles.yaml",
    )
    args = p.parse_args(argv)

    cfg_path = Path(args.config) if args.config else default_config_path()
    if not cfg_path.is_file():
        raise SystemExit(f"config not found: {cfg_path}")

    out = resolve(
        load_yaml(cfg_path),
        args.db.strip().lower(),
        args.profile or None,
        args.cpu or None,
        args.memory or None,
    )
    for k, v in out.items():
        print(f"{k}={v}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
