#!/usr/bin/env python3
"""A-suite quick smoke: no schema load / no runExperiment.

Checks:
  1) mock YAML + props static rules (warehouses=1, short phases, report flags)
  2) TCP + SQL connectivity from experiment YAML connections
  3) report/compare pipeline with synthetic fixtures

Usage:
  python3 scripts/lab/a-suite-quick-check.py --suite all
  python3 scripts/lab/a-suite-quick-check.py --suite a1 --no-sql
  python3 scripts/lab/a-suite-quick-check.py --suite a2 --tcp-only
"""

from __future__ import annotations

import argparse
import json
import re
import shutil
import subprocess
import sys
from datetime import datetime, timezone, timedelta
from pathlib import Path
from typing import Dict, List, Optional, Sequence, Tuple
from urllib.parse import unquote

try:
    import yaml
except ImportError:  # pragma: no cover
    print("ERROR: PyYAML required (pip install pyyaml)", file=sys.stderr)
    raise SystemExit(2)

ROOT = Path(__file__).resolve().parents[1]
PROFILE_DIR = ROOT / "generated" / "compare" / "a-mock"
COMPARE_SCRIPT = (
    ROOT / ".cursor" / "skills" / "habench-ha-report" / "scripts" / "generate_compare_report.py"
)
TZ8 = timezone(timedelta(hours=8))

SUITE_JOBS: Dict[str, List[Tuple[str, str]]] = {
    "a1": [
        ("PostgreSQL", "tpcc-postgresql-wh1-mock-1m"),
        ("MySQL", "tpcc-mysql-wh1-mock-1m"),
    ],
    "a2": [
        ("PostgreSQL", "tpcc-postgresql-wh1-mock-1m"),
        ("MySQL", "tpcc-mysql-wh1-mock-1m"),
        ("TiDB", "tpcc-tidb-wh1-mock-1m"),
        ("KaiwuDB", "tpcc-kaiwudb-wh1-mock-1m"),
        ("OceanBase", "tpcc-oceanbase-wh1-mock-1m"),
        ("CockroachDB", "tpcc-cockroachdb-wh1-mock-1m"),
        ("Yugabyte", "tpcc-yugabyte-wh1-mock-1m"),
    ],
    "a3": [
        ("PostgreSQL", "tpcc-postgresql-wh1-mock-1m"),
        ("MySQL", "tpcc-mysql-wh1-mock-1m"),
        ("TiDB", "tpcc-tidb-wh1-mock-1m"),
    ],
    "a4": [
        ("PostgreSQL", "tpcc-postgresql-wh1-mock-1m"),
        ("TiDB", "tpcc-tidb-wh1-mock-1m"),
        ("OceanBase", "tpcc-oceanbase-wh1-mock-1m"),
    ],
    "a5": [
        ("PostgreSQL", "sysbench-postgresql-stress-mock-1m"),
        ("MySQL", "sysbench-mysql-stress-mock-1m"),
        ("TiDB", "sysbench-tidb-stress-mock-1m"),
        ("KaiwuDB", "sysbench-kaiwudb-stress-mock-1m"),
        ("OceanBase", "sysbench-oceanbase-stress-mock-1m"),
        ("CockroachDB", "sysbench-cockroachdb-stress-mock-1m"),
        ("Yugabyte", "sysbench-yugabyte-stress-mock-1m"),
    ],
}


class Counters:
    def __init__(self) -> None:
        self.ok = 0
        self.fail = 0
        self.skip = 0

    def pass_(self, msg: str) -> None:
        print(f"OK    {msg}")
        self.ok += 1

    def bad(self, msg: str) -> None:
        print(f"FAIL  {msg}", file=sys.stderr)
        self.fail += 1

    def note(self, msg: str) -> None:
        print(f"SKIP  {msg}")
        self.skip += 1


def jobs_for(suite: str) -> List[Tuple[str, str]]:
    if suite == "all":
        # unique by yaml basename
        seen = set()
        out: List[Tuple[str, str]] = []
        for s in ("a2", "a5"):
            for label, name in SUITE_JOBS[s]:
                if name in seen:
                    continue
                seen.add(name)
                out.append((label, name))
        return out
    if suite == "full":
        out = []
        for s in ("a1", "a2", "a3", "a4", "a5"):
            out.extend(SUITE_JOBS[s])
        return out
    if suite not in SUITE_JOBS:
        raise SystemExit(f"unknown suite: {suite}")
    return list(SUITE_JOBS[suite])


def load_experiment(path: Path) -> dict:
    doc = yaml.safe_load(path.read_text(encoding="utf-8"))
    if not isinstance(doc, dict) or "experiment" not in doc:
        raise ValueError(f"missing experiment: {path}")
    return doc["experiment"]


def resolve_props(path_hint: str) -> Path:
    p = Path(path_hint)
    if p.is_file():
        return p
    # relative to target/run as in YAML
    cand = ROOT / "target" / "run" / path_hint
    if cand.is_file():
        return cand.resolve()
    cand2 = (ROOT / path_hint.lstrip("./")).resolve()
    if cand2.is_file():
        return cand2
    # common mock relative
    cand3 = PROFILE_DIR / Path(path_hint).name
    if cand3.is_file():
        return cand3
    raise FileNotFoundError(path_hint)


def check_static(exp: dict, yaml_path: Path, c: Counters) -> None:
    name = exp.get("name") or yaml_path.stem
    report = exp.get("report") or {}
    if not report.get("enabled", True):
        c.bad(f"static {name}: report.enabled should be true")
    else:
        c.pass_(f"static {name}: report.enabled")
    if report.get("collectHw") is not True:
        c.bad(f"static {name}: collectHw expected true (report/hw path)")
    else:
        c.pass_(f"static {name}: collectHw")

    phases = exp.get("phases") or {}
    total = int(phases.get("warmingUpSec") or 0) + int(phases.get("steadySec") or 0) + int(
        phases.get("postSteadySec") or 0
    )
    load = int(phases.get("loadDurationSec") or 0)
    dur = load if load > 0 else total
    if dur <= 0 or dur > 180:
        c.bad(f"static {name}: unexpected duration≈{dur}s (want short mock)")
    else:
        c.pass_(f"static {name}: short phases ≈{dur}s")

    driver = exp.get("driver") or {}
    dtype = driver.get("type")
    if dtype == "tpcc":
        props_path = resolve_props(str(driver.get("propertiesFile") or ""))
        text = props_path.read_text(encoding="utf-8")
        if re.search(r"(?m)^warehouses=1\s*$", text):
            c.pass_(f"static {name}: props warehouses=1")
        else:
            c.bad(f"static {name}: props warehouses!=1 ({props_path})")
        # quick path expects no forced reload
        if driver.get("prepareSchema") is True or driver.get("recreateSchema") is True:
            c.note(
                f"static {name}: prepare/recreateSchema still true "
                f"(load mode); quick mode does not import"
            )
        else:
            c.pass_(f"static {name}: no schema import flags")
    elif dtype == "sysbench":
        sb = driver.get("sysbench") or {}
        if sb.get("recreateSchema") is True:
            c.note(f"static {name}: sysbench.recreateSchema=true (load mode only)")
        else:
            c.pass_(f"static {name}: sysbench recreateSchema off")
    else:
        c.bad(f"static {name}: unknown driver.type={dtype}")

    conns = exp.get("connections") or []
    if not conns:
        c.bad(f"static {name}: no connections")
    else:
        c.pass_(f"static {name}: {len(conns)} connection(s)")


def parse_jdbc_endpoints(url: str) -> List[Tuple[str, str, int, str]]:
    """Parse JDBC URL into one-or-more (family, host, port, database).

    Supports multi-host PG URLs used by KaiwuDB / CRDB / Yugabyte:
      jdbc:postgresql://h1:p1,h2:p2,h3:p3/db?params
    """
    raw = url.strip()
    if raw.startswith("jdbc:"):
        raw = raw[5:]
    m = re.match(r"^(postgresql|postgres|mysql)://([^/?]+)(?:/([^?]*))?(?:\?(.*))?$", raw, re.I)
    if not m:
        raise ValueError(f"unsupported or unparseable jdbc url: {url[:120]}")
    scheme, hostpart, dbpath, _qs = m.group(1), m.group(2), m.group(3) or "", m.group(4)
    scheme_l = scheme.lower()
    if scheme_l in ("postgresql", "postgres"):
        family = "pg"
        default_port = 5432
        default_db = "defaultdb"
    else:
        family = "mysql"
        default_port = 3306
        default_db = "test"
    database = unquote(dbpath) if dbpath else default_db
    if not database:
        database = default_db

    endpoints: List[Tuple[str, str, int, str]] = []
    for piece in hostpart.split(","):
        piece = piece.strip()
        if not piece:
            continue
        # strip userinfo if present (rare in our YAMLs)
        if "@" in piece:
            piece = piece.rsplit("@", 1)[-1]
        if piece.startswith("[") and "]" in piece:
            # [ipv6]:port
            host, _, rest = piece[1:].partition("]")
            port_s = rest[1:] if rest.startswith(":") else ""
            port = int(port_s) if port_s else default_port
        elif piece.count(":") == 1:
            host, port_s = piece.split(":")
            port = int(port_s)
        else:
            host, port = piece, default_port
        if not host:
            raise ValueError(f"empty host in jdbc url piece: {piece!r}")
        endpoints.append((family, host, port, database))
    if not endpoints:
        raise ValueError(f"no hosts in jdbc url: {url[:120]}")
    return endpoints


def tcp_ok(host: str, port: int, timeout: float = 3.0) -> bool:
    import socket

    try:
        with socket.create_connection((host, port), timeout=timeout):
            return True
    except OSError:
        return False


def sql_ok_pg(host: str, port: int, user: str, password: str, database: str, timeout: int) -> Tuple[bool, str]:
    if shutil.which("psql") is None:
        return False, "psql missing"
    env = dict(**{k: v for k, v in __import__("os").environ.items()})
    env["PGPASSWORD"] = password or ""
    env["PGCONNECT_TIMEOUT"] = str(timeout)
    cmd = [
        "psql",
        f"host={host} port={port} user={user} dbname={database} sslmode=disable",
        "-Atc",
        "SELECT 1",
    ]
    try:
        p = subprocess.run(cmd, env=env, capture_output=True, text=True, timeout=timeout + 2)
    except subprocess.TimeoutExpired:
        return False, "timeout"
    out = (p.stdout or "").strip()
    if p.returncode == 0 and out == "1":
        return True, "ok"
    return False, (p.stderr or p.stdout or f"rc={p.returncode}").strip()[:200]


def sql_ok_mysql(
    host: str, port: int, user: str, password: str, database: str, timeout: int
) -> Tuple[bool, str]:
    if shutil.which("mysql") is None:
        return False, "mysql client missing"
    env = dict(**{k: v for k, v in __import__("os").environ.items()})
    env["MYSQL_PWD"] = password or ""
    # Prefer longer handshake wait; lab MySQL sometimes slow to greet.
    connect_timeout = max(timeout, 8)
    cmd = [
        "mysql",
        f"-h{host}",
        f"-P{port}",
        f"-u{user}",
        f"--connect-timeout={connect_timeout}",
        "--protocol=TCP",
        "--ssl-mode=DISABLED",
        "-N",
        "-e",
        "SELECT 1",
        database or "test",
    ]
    try:
        p = subprocess.run(
            cmd, env=env, capture_output=True, text=True, timeout=connect_timeout + 4
        )
    except subprocess.TimeoutExpired:
        return False, "timeout"
    out = (p.stdout or "").strip()
    err = (p.stderr or "").strip()
    if p.returncode == 0 and "1" in out:
        return True, "ok"
    # Older mysql clients may not know --ssl-mode; retry without it.
    if "unknown option" in err.lower() or "ssl-mode" in err.lower():
        cmd2 = [x for x in cmd if not x.startswith("--ssl-mode")]
        try:
            p2 = subprocess.run(
                cmd2, env=env, capture_output=True, text=True, timeout=connect_timeout + 4
            )
        except subprocess.TimeoutExpired:
            return False, "timeout"
        out2 = (p2.stdout or "").strip()
        if p2.returncode == 0 and "1" in out2:
            return True, "ok"
        return False, (p2.stderr or p2.stdout or f"rc={p2.returncode}").strip()[:200]
    return False, (err or out or f"rc={p.returncode}").strip()[:200]


def check_connectivity(exp: dict, do_tcp: bool, do_sql: bool, c: Counters, timeout: int) -> None:
    name = exp.get("name") or "?"
    conns = exp.get("connections") or []
    # dedupe host:port
    seen = set()
    for conn in conns:
        url = str(conn.get("url") or "")
        user = str(conn.get("user") or "")
        password = "" if conn.get("password") is None else str(conn.get("password"))
        try:
            endpoints = parse_jdbc_endpoints(url)
        except Exception as e:  # noqa: BLE001
            c.bad(f"conn {name}: parse jdbc failed: {e}")
            continue
        for family, host, port, database in endpoints:
            key = f"{family}|{host}:{port}"
            if key in seen:
                continue
            seen.add(key)
            label = f"{name} {host}:{port}"
            if do_tcp:
                if tcp_ok(host, port, timeout=float(timeout)):
                    c.pass_(f"tcp  {label}")
                else:
                    c.bad(f"tcp  {label}")
                    continue
            if do_sql:
                if family == "pg":
                    ok, detail = sql_ok_pg(host, port, user, password, database, timeout)
                else:
                    ok, detail = sql_ok_mysql(host, port, user, password, database, timeout)
                if detail.endswith("missing"):
                    c.note(f"sql  {label}: {detail}")
                elif ok:
                    c.pass_(f"sql  {label}")
                else:
                    c.bad(f"sql  {label}: {detail}")


def tiny_png(path: Path) -> None:
    # minimal valid 1x1 PNG
    data = bytes.fromhex(
        "89504e470d0a1a0a0000000d4948445200000001000000010802000000907753"
        "de0000000c4944415408d763f8cfc0e0000000030001cfa2d4e00000000049454e44ae426082"
    )
    path.write_bytes(data)


def synthetic_report(dir_path: Path, label: str, driver: str) -> None:
    dir_path.mkdir(parents=True, exist_ok=True)
    now = datetime.now(TZ8).strftime("%Y-%m-%d %H:%M:%S %z")
    exp_id = dir_path.name
    md = f"""# Habench 压力性能测试报告：{exp_id}

- **生成时间**：{now}
- **实验 ID**：`{exp_id}`
- **驱动**：{driver}
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**峰值 TPS 1.0 · 平均 TPS 1.0**
- **说明**：A-suite quick synthetic fixture（不导入、不发压）。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | {label} |
| 压测场景 | {driver} |
| 测试类型 | 压力测试（stress） |
| JDBC 端点数 | 1 |
| 连接地址（主机:端口） | 127.0.0.1:0 |
| 发压线程数（连接数） | 1 |
| 峰值 TPS（窗口 max） | 1.0 |
| 平均 TPS（窗口） | 1.0 |
| 稳态 TPS（RTO 基线） | 1.0 |
"""
    (dir_path / "report.md").write_text(md, encoding="utf-8")
    (dir_path / "report.html").write_text(
        f"<html><body><h1>{exp_id}</h1><p>synthetic quick fixture</p></body></html>",
        encoding="utf-8",
    )
    tiny_png(dir_path / "report_tps.png")
    if driver == "tpcc":
        tiny_png(dir_path / "report_tpmc.png")
    series = [[0.0, 1.0], [10.0, 1.0], [20.0, 1.0]]
    (dir_path / "tps_series.json").write_text(json.dumps(series), encoding="utf-8")
    (dir_path / "report.json").write_text(
        json.dumps({"name": exp_id, "driver": driver, "synthetic": True}, indent=2),
        encoding="utf-8",
    )
    (dir_path / "evidence.json").write_text(
        json.dumps(
            {
                "run_id": exp_id,
                "source_ref": "a-suite-quick-check synthetic",
                "scenario": driver,
                "synthetic": True,
            },
            indent=2,
        ),
        encoding="utf-8",
    )


def check_report_pipeline(jobs: Sequence[Tuple[str, str]], c: Counters, out_root: Path) -> None:
    if not COMPARE_SCRIPT.is_file():
        c.bad(f"report: missing compare script {COMPARE_SCRIPT}")
        return
    stamp = datetime.now(TZ8).strftime("%Y%m%d-%H%M%S")
    batch = out_root / f"a-quick-report-{stamp}"
    fixtures: List[Tuple[str, Path]] = []
    # use first two unique drivers for compare; if only one job, duplicate labels still need 2 dirs
    selected = list(jobs[:2]) if len(jobs) >= 2 else list(jobs) * 2
    if len(jobs) == 1:
        selected = [(jobs[0][0], jobs[0][1]), (jobs[0][0] + "-B", jobs[0][1])]
    for i, (label, name) in enumerate(selected[:2]):
        driver = "tpcc" if name.startswith("tpcc-") else "sysbench"
        d = batch / f"fixture-{i}-{name}"
        synthetic_report(d, label, driver)
        # layout check
        missing = [f for f in ("report.md", "report.html", "report_tps.png") if not (d / f).is_file()]
        if missing:
            c.bad(f"report fixture {d.name}: missing {missing}")
        else:
            c.pass_(f"report fixture {d.name}: md/html/tps present")
        fixtures.append((label, d))

    out = batch / "compare-out"
    cmd = [
        sys.executable,
        str(COMPARE_SCRIPT),
        "--inputs",
        ",".join(str(p) for _, p in fixtures),
        "--labels",
        ",".join(lbl for lbl, _ in fixtures),
        "--overlay",
        "-o",
        str(out),
    ]
    p = subprocess.run(cmd, capture_output=True, text=True)
    if p.returncode != 0:
        c.bad(f"report compare failed: {(p.stderr or p.stdout)[:300]}")
        return
    if (out / "compare.html").is_file() and (out / "compare.md").is_file():
        c.pass_(f"report compare OK -> {out}")
    else:
        c.bad(f"report compare missing outputs under {out}")


def main(argv: Optional[Sequence[str]] = None) -> int:
    ap = argparse.ArgumentParser(description="A-suite quick smoke (no import / no load)")
    ap.add_argument("--suite", default="all", help="a1|a2|a3|a4|a5|all|full")
    ap.add_argument("--profile-dir", default=str(PROFILE_DIR))
    ap.add_argument("--tcp-only", action="store_true")
    ap.add_argument("--no-sql", action="store_true")
    ap.add_argument("--no-connect", action="store_true", help="Skip TCP/SQL; static+report only")
    ap.add_argument("--no-report", action="store_true")
    ap.add_argument("--timeout", type=int, default=3)
    ap.add_argument(
        "--out",
        default=str(ROOT / "generated" / "batch"),
        help="Where to write synthetic report fixtures",
    )
    args = ap.parse_args(argv)

    profile = Path(args.profile_dir)
    jobs = jobs_for(args.suite)
    c = Counters()
    do_tcp = not args.no_connect
    do_sql = do_tcp and not args.tcp_only and not args.no_sql

    print(f"=== A-suite quick check suite={args.suite} jobs={len(jobs)} ===")
    print(f"mode: no-import / no-runExperiment  tcp={int(do_tcp)} sql={int(do_sql)}")
    print()

    for label, name in jobs:
        yaml_path = profile / f"{name}.yaml"
        if not yaml_path.is_file():
            c.bad(f"missing yaml {yaml_path}")
            continue
        try:
            exp = load_experiment(yaml_path)
        except Exception as e:  # noqa: BLE001
            c.bad(f"parse {yaml_path.name}: {e}")
            continue
        print(f"-- {label} ({name}) --")
        check_static(exp, yaml_path, c)
        if do_tcp or do_sql:
            check_connectivity(exp, do_tcp=do_tcp, do_sql=do_sql, c=c, timeout=args.timeout)
        print()

    if not args.no_report:
        print("-- report / compare pipeline --")
        check_report_pipeline(jobs, c, Path(args.out))
        print()

    print(f"=== summary OK={c.ok} FAIL={c.fail} SKIP={c.skip} ===")
    return 1 if c.fail else 0


if __name__ == "__main__":
    raise SystemExit(main())
