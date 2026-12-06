#!/usr/bin/env python3
"""Copy a generated ha-node bundle (scripts + per-host per-db node.env.<db>) to DB hosts.

Remote layout (multi-db safe)::

    /data/fyx/habench/
      _common.sh
      tidb-inject.sh / tidb-recover.sh / ...
      node.env.tidb
      node.env.kaiwudb
      node.env.oceanbase
      ...

Scripts resolve ``node.env.<db>`` from their own name (see ``_common.sh``).
Installing one DB never overwrites another DB's ``node.env.*``.

Transport: **one SSH per host** — local ``tar`` streamed into remote extract
(scripts + all selected ``node.env.<db>`` for that host in a single session).

Bundle layouts accepted:

1. Single-DB: ``bundle/<host>/node.env``  (HAB_DB inside, or ``--db``)
2. Multi-DB:  ``bundle/<db>/<host>/node.env``
"""

from __future__ import annotations

import argparse
import io
import os
import re
import subprocess
import sys
import tarfile
from collections import defaultdict
from pathlib import Path
from typing import Dict, List, Optional, Sequence, Tuple


def ensure_ssh_auth_sock() -> None:
    """Use gnome-keyring agent when SSH_AUTH_SOCK is unset (lab root@*:2233)."""
    if os.environ.get("SSH_AUTH_SOCK"):
        return
    uid = os.getuid()
    for cand in (f"/run/user/{uid}/keyring/ssh", f"/run/user/{uid}/keyring/.ssh"):
        if os.path.exists(cand):
            os.environ["SSH_AUTH_SOCK"] = cand
            print(f"note: using SSH_AUTH_SOCK={cand}", file=sys.stderr)
            return


SCRIPT_NAMES = (
    "_common.sh",
    "kaiwudb-inject.sh",
    "kaiwudb-recover.sh",
    "tidb-inject.sh",
    "tidb-recover.sh",
    "oceanbase-inject.sh",
    "oceanbase-recover.sh",
    "cockroachdb-inject.sh",
    "cockroachdb-recover.sh",
    "yugabyte-inject.sh",
    "yugabyte-recover.sh",
    "tdengine-inject.sh",
    "tdengine-recover.sh",
    "iotdb-inject.sh",
    "iotdb-recover.sh",
)

LAB_START_NAMES = (
    "_common.sh",
    "kaiwudb-start.sh",
    "tidb-start.sh",
    "postgresql-start.sh",
    "mysql-start.sh",
    "oceanbase-start.sh",
    "tdengine-start.sh",
    "cockroachdb-start.sh",
    "yugabyte-start.sh",
)

CGROUP_NAMES = (
    "_common.sh",
    "resolve_profile.py",
    "setup-cgroup2.sh",
    "db-start.sh",
    "db-reattach.sh",
    "db-status.sh",
    "limit-keeper.sh",
    "README.md",
)

_HAB_DB_RE = re.compile(r"^HAB_DB=(.+)$", re.M)


def read_hab_db(env_path: Path) -> Optional[str]:
    text = env_path.read_text(encoding="utf-8")
    m = _HAB_DB_RE.search(text)
    if not m:
        return None
    return m.group(1).strip().strip("\"'")


def ssh_base(ssh_user: str, ssh_port: int, identity: str) -> List[str]:
    cmd = [
        "ssh",
        "-o",
        "BatchMode=yes",
        "-o",
        "StrictHostKeyChecking=accept-new",
        "-p",
        str(ssh_port),
    ]
    if identity:
        cmd.extend(["-i", identity])
    return cmd


def discover_targets(
    bundle: Path, db_arg: str
) -> List[Tuple[str, Path, str]]:
    """Return list of (host, host_dir, db)."""
    out: List[Tuple[str, Path, str]] = []

    # Multi-DB: bundle/<db>/<host>/node.env
    sub_dbs = sorted(
        d.name
        for d in bundle.iterdir()
        if d.is_dir() and any((h / "node.env").is_file() for h in d.iterdir() if h.is_dir())
    )
    if sub_dbs and all(
        not (bundle / h / "node.env").is_file()
        for h in bundle.iterdir()
        if h.is_dir()
    ):
        for db in sub_dbs:
            if db_arg and db != db_arg:
                continue
            db_dir = bundle / db
            for host_dir in sorted(db_dir.iterdir()):
                if host_dir.is_dir() and (host_dir / "node.env").is_file():
                    out.append((host_dir.name, host_dir, db))
        return out

    # Single-DB: bundle/<host>/node.env
    for host_dir in sorted(bundle.iterdir()):
        if not host_dir.is_dir() or not (host_dir / "node.env").is_file():
            continue
        db = db_arg or read_hab_db(host_dir / "node.env") or bundle.name
        if db_arg and db != db_arg:
            continue
        out.append((host_dir.name, host_dir, db))
    return out


def build_payload_tar(
    templates: Path,
    envs: Sequence[Tuple[str, Path]],
    with_lab_start: bool = False,
    with_cgroup: bool = False,
) -> bytes:
    """Build a tar with scripts + node.env.<db> (flat names for remote extract)."""
    scripts_dir = templates.parent
    repo = scripts_dir.parent
    buf = io.BytesIO()
    with tarfile.open(fileobj=buf, mode="w") as tar:
        for name in SCRIPT_NAMES:
            src = templates / name
            if not src.is_file():
                continue
            tar.add(src, arcname=name)
        if with_lab_start:
            lab = scripts_dir / "lab-start"
            for name in LAB_START_NAMES:
                src = lab / name
                if src.is_file():
                    tar.add(src, arcname=f"lab-start/{name}")
        if with_cgroup:
            cg = scripts_dir / "cgroup"
            cfg = repo / "config" / "resource-profiles.yaml"
            if cfg.is_file():
                tar.add(cfg, arcname="cgroup/resource-profiles.yaml")
            for name in CGROUP_NAMES:
                src = cg / name
                if src.is_file():
                    tar.add(src, arcname=f"cgroup/{name}")
        for db, env_path in envs:
            if not env_path.is_file():
                raise SystemExit(f"missing {env_path}")
            tar.add(env_path, arcname=f"node.env.{db}")
    return buf.getvalue()


def install_host_once(
    host: str,
    envs: Sequence[Tuple[str, Path]],
    remote_dir: str,
    ssh_user: str,
    ssh_port: int,
    identity: str,
    dry_run: bool,
    templates: Path,
    with_lab_start: bool = False,
    with_cgroup: bool = False,
) -> None:
    """One SSH session per host: stream tar → mkdir/extract/chmod/ls."""
    payload = build_payload_tar(
        templates, envs, with_lab_start=with_lab_start, with_cgroup=with_cgroup
    )
    dbs = [db for db, _ in envs]
    remote_cmd = (
        f"mkdir -p {remote_dir} {remote_dir}/lab-start {remote_dir}/cgroup && "
        f"tar -xf - -C {remote_dir} && "
        f"chmod +x {remote_dir}/*.sh {remote_dir}/lab-start/*.sh {remote_dir}/cgroup/*.sh "
        f"{remote_dir}/cgroup/resolve_profile.py 2>/dev/null || true; "
        f"echo HAB_INSTALL_OK host={host} dbs={','.join(dbs)}; "
        f"ls -1 {remote_dir}/node.env* 2>/dev/null || true"
    )
    cmd = ssh_base(ssh_user, ssh_port, identity) + [f"{ssh_user}@{host}", remote_cmd]
    print(
        f"+ ssh … {ssh_user}@{host}  # 1 session, "
        f"{len(payload)} bytes tar, dbs={','.join(dbs)}",
        file=sys.stderr,
    )
    if dry_run:
        print(f"  (dry-run) would extract to {remote_dir}:", file=sys.stderr)
        for name in SCRIPT_NAMES:
            if (templates / name).is_file():
                print(f"    {name}", file=sys.stderr)
        for db, env_path in envs:
            print(f"    node.env.{db} <- {env_path}", file=sys.stderr)
        return

    proc = subprocess.run(
        cmd,
        input=payload,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        check=False,
    )
    if proc.stdout:
        sys.stdout.buffer.write(proc.stdout)
    if proc.stderr:
        sys.stderr.buffer.write(proc.stderr)
    if proc.returncode != 0:
        raise SystemExit(f"install failed on {host} (exit {proc.returncode})")


def main(argv: Optional[Sequence[str]] = None) -> int:
    ensure_ssh_auth_sock()
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument(
        "--bundle",
        required=True,
        help="ha-node bundle root: .../<db> or .../ha-node-bundle (multi-db)",
    )
    p.add_argument(
        "--remote-dir",
        default="/data/fyx/habench",
        help="Target directory on each DB host (must match YAML --ha-script-dir)",
    )
    p.add_argument(
        "--db",
        default="",
        help="Only install this DB's node.env.<db> (multi-db bundle filter)",
    )
    p.add_argument("--ssh-user", default="root")
    p.add_argument("--ssh-port", type=int, default=22)
    p.add_argument("--ssh-identity", default="", help="Optional SSH private key path")
    p.add_argument("--host", action="append", default=[], help="Only install these hosts")
    p.add_argument(
        "--with-lab-start",
        action="store_true",
        help="Also install scripts/lab-start/* under remote-dir/lab-start/",
    )
    p.add_argument(
        "--with-cgroup",
        action="store_true",
        help="Also install scripts/cgroup/* + resource-profiles.yaml under remote-dir/cgroup/",
    )
    p.add_argument("--dry-run", action="store_true")
    args = p.parse_args(argv)

    bundle = Path(args.bundle)
    if not bundle.is_dir():
        raise SystemExit(f"bundle not found: {bundle}")

    targets = discover_targets(bundle, args.db)
    if args.host:
        want = set(args.host)
        targets = [t for t in targets if t[0] in want]
    if not targets:
        raise SystemExit(f"no per-host node.env under {bundle}")

    # Group by host → one SSH per machine (all DBs in that session).
    by_host: Dict[str, List[Tuple[str, Path]]] = defaultdict(list)
    for host, host_dir, db in targets:
        if not db or db in (".", ".."):
            raise SystemExit(f"cannot infer HAB_DB for {host_dir}/node.env (pass --db)")
        by_host[host].append((db, host_dir / "node.env"))

    templates = Path(__file__).resolve().parent
    for host in sorted(by_host):
        envs = sorted(by_host[host], key=lambda x: x[0])
        install_host_once(
            host,
            envs,
            args.remote_dir,
            args.ssh_user,
            args.ssh_port,
            args.ssh_identity,
            args.dry_run,
            templates,
            with_lab_start=args.with_lab_start,
            with_cgroup=args.with_cgroup,
        )
        for db, _env in envs:
            print(
                f"installed {db}@{host} -> {args.remote_dir}/node.env.{db}",
                file=sys.stderr,
            )
    print(
        f"done: {len(by_host)} host(s), {len(targets)} db-env(s), "
        f"{len(by_host)} SSH session(s)",
        file=sys.stderr,
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
