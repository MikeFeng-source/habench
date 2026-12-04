#!/usr/bin/env python3
"""Generate a runnable habench experiment YAML from CLI parameters."""

from __future__ import annotations

import argparse
import re
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import List, Optional, Sequence, Tuple


@dataclass(frozen=True)
class DbPreset:
    jdbc_driver: str
    url_template: str  # {host} {port} {database}
    default_db: str
    default_user: str
    default_password: str
    process_name: str
    properties_file: str
    tsbs_target: str


PRESETS = {
    "kaiwudb": DbPreset(
        jdbc_driver="org.postgresql.Driver",
        url_template="jdbc:postgresql://{host}:{port}/{database}?sslmode=disable",
        default_db="defaultdb",
        default_user="root",
        default_password="",
        process_name="kwbase",
        properties_file="props.cluster.local",
        tsbs_target="kaiwudb2.0",
    ),
    "postgresql": DbPreset(
        jdbc_driver="org.postgresql.Driver",
        url_template="jdbc:postgresql://{host}:{port}/{database}?sslmode=disable",
        default_db="postgres",
        default_user="postgres",
        default_password="postgres",
        process_name="postgres",
        properties_file="props.postgresql.local",
        tsbs_target="postgresql",
    ),
    "tdengine": DbPreset(
        jdbc_driver="com.taosdata.jdbc.TSDBDriver",
        url_template="jdbc:TAOS-WS://{host}:{port}/",
        default_db="benchmark",
        default_user="root",
        default_password="taosdata",
        process_name="taosd",
        properties_file="props.tdengine.local",
        tsbs_target="TDengine",
    ),
    "tidb": DbPreset(
        jdbc_driver="com.mysql.cj.jdbc.Driver",
        url_template=(
            "jdbc:mysql://{host}:{port}/{database}"
            "?useSSL=false&allowPublicKeyRetrieval=true"
            "&useServerPrepStmts=true&rewriteBatchedStatements=true"
            # TiDB DDL (schema prepare) often exceeds 30s; keep socket open longer.
            "&connectTimeout=5000&socketTimeout=300000"
        ),
        default_db="test",
        default_user="root",
        default_password="",
        process_name="tidb-server",
        properties_file="props.tidb.local",
        tsbs_target="mysql",
    ),
    "mysql": DbPreset(
        jdbc_driver="com.mysql.cj.jdbc.Driver",
        url_template=(
            "jdbc:mysql://{host}:{port}/{database}"
            "?useSSL=false&allowPublicKeyRetrieval=true"
            "&useServerPrepStmts=true&rewriteBatchedStatements=true"
            "&connectTimeout=5000&socketTimeout=120000"
        ),
        default_db="test",
        default_user="root",
        default_password="",
        process_name="mysqld",
        properties_file="props.mysql.local",
        tsbs_target="mysql",
    ),
}

# Protocol aliases → which JDBC preset family to use when --db is generic
PROTOCOL_HINT = {
    "pg": "postgresql",
    "postgresql": "postgresql",
    "postgres": "postgresql",
    "mysql": "mysql",
    "tidb": "tidb",
}


def parse_duration(raw: str) -> int:
    """Return seconds. Accepts 600, 600s, 10m, 10min, 1h."""
    text = raw.strip().lower()
    m = re.fullmatch(r"(\d+)\s*(s|sec|secs|m|min|mins|h|hr|hour|hours)?", text)
    if not m:
        raise argparse.ArgumentTypeError(f"invalid duration: {raw}")
    n = int(m.group(1))
    unit = m.group(2) or "s"
    if unit in ("s", "sec", "secs"):
        return n
    if unit in ("m", "min", "mins"):
        return n * 60
    if unit in ("h", "hr", "hour", "hours"):
        return n * 3600
    raise argparse.ArgumentTypeError(f"invalid duration unit in: {raw}")


def parse_endpoints(raw: str) -> List[Tuple[str, int]]:
    """Parse 'h1:p1,h2:p2' or space-separated list."""
    parts = re.split(r"[,;\s]+", raw.strip())
    out: List[Tuple[str, int]] = []
    for p in parts:
        if not p:
            continue
        if ":" not in p:
            raise argparse.ArgumentTypeError(f"endpoint must be host:port, got: {p}")
        host, port_s = p.rsplit(":", 1)
        out.append((host, int(port_s)))
    if not out:
        raise argparse.ArgumentTypeError("at least one endpoint required")
    return out


def yaml_quote(s: str) -> str:
    if s == "":
        return '""'
    if re.search(r'[:#{}[\],&*?|<>=!%@`]|\s', s) or s in ("true", "false", "null"):
        return '"' + s.replace("\\", "\\\\").replace('"', '\\"') + '"'
    return s


def indent_block(text: str, n: int) -> str:
    pad = " " * n
    return "\n".join(pad + line if line else line for line in text.splitlines())


def build_pg_multi_host_url(
    endpoints: Sequence[Tuple[str, int]],
    database: str,
) -> str:
    """Single PostgreSQL/Kaiwu JDBC URL with driver-level host failover."""
    hosts = ",".join(f"{h}:{p}" for h, p in endpoints)
    return (
        f"jdbc:postgresql://{hosts}/{database}"
        f"?sslmode=disable"
        f"&loadBalanceHosts=true"
        f"&targetServerType=any"
        f"&connectTimeout=2"
        f"&loginTimeout=2"
        f"&socketTimeout=30"
    )


def build_connections(
    endpoints: Sequence[Tuple[str, int]],
    preset: DbPreset,
    database: str,
    user: str,
    password: str,
    jdbc_mode: str = "multi-host",
) -> str:
    """
    jdbc_mode:
      - multi-host (default for PG family): one URL listing all hosts; driver fails over
      - per-node: one connection entry per host (app round-robin / failover)
    """
    use_multi = (
        jdbc_mode == "multi-host"
        and "postgresql" in preset.jdbc_driver.lower()
        and len(endpoints) >= 1
    )
    if use_multi:
        url = build_pg_multi_host_url(endpoints, database)
        return "\n".join(
            [
                "- name: cluster",
                f"  url: {url}",
                f"  driver: {preset.jdbc_driver}",
                f"  user: {user}",
                f"  password: {yaml_quote(password)}",
                "  role: primary",
                "  failover: on-error",
            ]
        )
    lines: List[str] = []
    for i, (host, port) in enumerate(endpoints):
        name = f"db-n{i + 1}"
        role = "primary" if i == 0 else "replica"
        url = preset.url_template.format(host=host, port=port, database=database)
        lines.append(f"- name: {name}")
        lines.append(f"  url: {url}")
        lines.append(f"  driver: {preset.jdbc_driver}")
        lines.append(f"  user: {user}")
        lines.append(f"  password: {yaml_quote(password)}")
        lines.append(f"  role: {role}")
        lines.append("  failover: on-error")
    return "\n".join(lines)


def tidb_recover_cmd(port: int) -> str:
    """Restart tiup-managed tidb systemd unit; wait until SQL port listens (not just unit active)."""
    unit = f"tidb-{port}"
    return (
        f"bash -lc 'set -e; "
        f"systemctl start {unit} || true; "
        f"for i in $(seq 1 90); do "
        # Prefer real readiness: :port LISTEN. systemctl can be active while orphan/crash-loop.
        f"ss -lnt 2>/dev/null | grep -q \":{port} \" && exit 0; "
        f"ss -lnt 2>/dev/null | grep -q \":{port}$\" && exit 0; "
        f"sleep 1; done; "
        f"echo recover_failed unit={unit} port={port} "
        f"status=$(systemctl is-active {unit} || true) >&2; exit 1'"
    )


def kaiwudb_recover_cmd(
    host: str,
    port: int,
    node_index: int,
    endpoints: Sequence[Tuple[str, int]],
    kwbase_home: str,
) -> str:
    """Inline recover shell matching lab kwbase start flags (runs on killed host via SSH)."""
    locality = f"region=n{node_index + 1}"
    # Lab: SQL 26267/8/9 → HTTP 8081/2/3; brpc is always host:36357
    http_port = 8080 + node_index + 1
    store = f"./kwbase-data{node_index + 1}"
    join = ",".join(f"{h}:{p}" for h, p in endpoints)
    # single-quoted remote shell; KWBASE_HOME must exist on each DB host
    return (
        f"bash -lc 'set -e; "
        f"cd {kwbase_home}; "
        f"if pidof kwbase >/dev/null 2>&1 || pgrep -x kwbase >/dev/null 2>&1; then exit 0; fi; "
        f"./kwbase start --insecure "
        f"--listen-addr={host}:{port} "
        f"--http-addr={host}:{http_port} "
        f"--store={store} "
        f"--join={join} "
        f"--locality={locality} "
        f"--brpc-addr={host}:36357 "
        f"--background "
        f">>kwbase-recover-{port}.log 2>&1; "
        f"for i in $(seq 1 30); do "
        f"pidof kwbase >/dev/null 2>&1 && exit 0; "
        f"pgrep -x kwbase >/dev/null 2>&1 && exit 0; "
        f"sleep 1; done; "
        f"echo recover_failed see kwbase-recover-{port}.log >&2; exit 1'"
    )


def build_chaos(
    ha: bool,
    endpoints: Sequence[Tuple[str, int]],
    process_name: str,
    chaos_mode: str,
    cycle_sec: int,
    recover_command: str,
    ssh_user: str,
    ssh_port: int,
    use_sql_port: bool,
    db: str,
    kwbase_home: str,
) -> str:
    if not ha:
        return """enabled: true
mode: noop"""

    mode = chaos_mode
    if mode == "auto":
        mode = "chaosblade" if len(endpoints) >= 1 else "noop"

    if mode == "noop":
        return """enabled: true
mode: noop"""

    if mode == "docker":
        return f"""enabled: true
mode: docker
scenario: docker-stop-container
targetContainer: habench-db-node1
sqlPortBase: {endpoints[0][1]}
autoStartCluster: false
autoRecoverContainer: true"""

    # chaosblade (default for HA)
    multi = len(endpoints) > 1
    targets = []
    for i, (host, port) in enumerate(endpoints):
        lines = [
            "  - bladeTarget: remote",
            f"    targetHost: {host}",
            f"    processName: {process_name}",
        ]
        # PID for kill: processName alone is NOT used by ChaosProcessPidResolver.
        # TiDB: sqlPort is reliable (LISTEN :4000). KaiwuDB: opt-in via --use-sql-port.
        if db in ("tidb",) or use_sql_port:
            lines.append(f"    sqlPort: {port}")
        if db in ("tidb",):
            # Fallback matcher if ss/lsof PID lookup fails on some hosts.
            lines.append("    processCmd: tidb-server")
        # Per-node recover: never use "systemctl … || true" (masks failed restarts → multi-node death).
        if recover_command:
            lines.append(f"    recoverCommand: {yaml_quote(recover_command)}")
        elif db in ("kaiwudb", "kwdb", "kwbase"):
            home = kwbase_home or "/data/fyx/kaiwudb"
            lines.append(
                "    recoverCommand: "
                + yaml_quote(kaiwudb_recover_cmd(host, port, i, endpoints, home))
            )
        elif db in ("tidb",):
            lines.append("    recoverCommand: " + yaml_quote(tidb_recover_cmd(port)))
        targets.append("\n".join(lines))
    blade_targets = "\n".join(targets)
    # Global fallback only when not kaiwudb / no per-target command
    if recover_command:
        recover_line = f"recoverCommand: {yaml_quote(recover_command)}"
    elif db in ("kaiwudb", "kwdb", "kwbase"):
        recover_line = (
            "# recoverCommand is set per bladeTargets (real kwbase start; edit KWBASE path)"
        )
    elif db in ("tidb",):
        recover_line = (
            "# recoverCommand is set per bladeTargets (systemctl start tidb-<port>)"
        )
    else:
        recover_line = (
            f"recoverCommand: {yaml_quote(f'systemctl start {process_name}')}"
        )
    selection = "random" if multi else "all"
    return f"""enabled: true
mode: chaosblade
scenario: kill-db-process
bladePath: blade
sshUser: {ssh_user}
sshPort: {ssh_port}
signal: "9"
autoDestroy: false
targetSelection: {selection}
cycleIntervalSec: {cycle_sec}
cycleCount: 0
{recover_line}
bladeTargets:
{blade_targets}"""


def build_sysbench_driver(preset: DbPreset, ha: bool) -> str:
    mix = """      mix:
        pointSelect: 0
        simpleRange: 0
        sumRange: 0
        orderRange: 0
        distinctRange: 0
        indexUpdate: 0
        nonIndexUpdate: 0
        delete: 0
        insert: 100""" if ha else """      mix:
        pointSelect: 10
        simpleRange: 15
        sumRange: 5
        orderRange: 5
        distinctRange: 5
        indexUpdate: 15
        nonIndexUpdate: 15
        delete: 15
        insert: 15"""
    return f"""type: sysbench
    propertiesFile: {preset.properties_file}
    sysbench:
      tables: 4
      tableSize: 10000
      threads: 8
      reportIntervalSec: 10
      rangeSize: 100
      recreateSchema: true
      tablePrefix: sbtest
{mix}"""


def build_tpcc_driver(preset: DbPreset) -> str:
    return f"""type: tpcc
    propertiesFile: {preset.properties_file}
    # prepareSchema: true"""


def build_tsbs_driver(preset: DbPreset, user: str, password: str, database: str) -> str:
    return f"""type: tsbs
    propertiesFile: {preset.properties_file}
    tsbs:
      target: {preset.tsbs_target}
      useCase: cpu-only
      scale: 100
      seed: 123
      timestampStart: "2016-01-01T00:00:00Z"
      timestampEnd: "2016-01-01T01:00:00Z"
      generateData: true
      workers: 4
      batchSize: 1000
      reportingPeriodSec: 10
      dbName: {database if database != "defaultdb" else "benchmark"}
      user: {user}
      password: {yaml_quote(password)}
      runQueries: false"""


def build_phases(duration_sec: int, ha: bool) -> str:
    warmup = min(120, max(30, duration_sec // 10))
    post = 45 if ha else 30
    if ha:
        # loadDurationSec covers warmup+steady window used by insert-HA profiles
        return f"""loadDurationSec: {duration_sec}
    warmingUpSec: {warmup}
    warmupEarlyExit: false
    steadySec: 0
    postSteadySec: {post}
    recoveryStableSec: 30
    recoveryTimeoutSec: {max(300, duration_sec)}
    degradeDetectTimeoutSec: 120
    # false (default): keep pressing during kill; true: drain + full reconnect (TPS→0)
    quiesceBeforeFault: false
    quiesceDrainSec: 10"""
    steady = max(30, duration_sec - warmup - post)
    return f"""warmingUpSec: {warmup}
    steadySec: {steady}
    postSteadySec: {post}
    recoveryStableSec: 20
    recoveryTimeoutSec: 300
    degradeDetectTimeoutSec: 60"""


def build_snapshot_verify(scene: str, ha: bool) -> str:
    if scene == "sysbench":
        tables = "\n".join(f"      - sbtest{i}" for i in range(1, 5))
        return f"""snapshot:
    enabled: true
    tables:
{tables}
  verify:
    enabled: true
    maxRowDelta: {"0" if ha else "500"}
    maxRpoRequests: -1
    accountingHa: {"true" if ha else "false"}"""
    if scene == "tpcc":
        return """snapshot:
    enabled: true
    tables:
      - bmsql_history
      - bmsql_oorder
      - bmsql_order_line
  verify:
    enabled: true
    maxRowDelta: 0
    maxRpoRequests: -1
    accountingHa: true"""
    return """snapshot:
    enabled: false
  verify:
    enabled: false"""


def resolve_preset(db: str, protocol: str) -> DbPreset:
    key = db.strip().lower()
    aliases = {
        "kwdb": "kaiwudb",
        "kwbase": "kaiwudb",
        "kaiwu": "kaiwudb",
        "pg": "postgresql",
        "postgres": "postgresql",
        "pingcap": "tidb",
    }
    key = aliases.get(key, key)
    if key in PRESETS:
        preset = PRESETS[key]
    else:
        raise SystemExit(f"unsupported --db {db!r}; supported: {', '.join(sorted(PRESETS))}")

    proto = protocol.strip().lower()
    if proto in ("", "auto"):
        return preset
    if key in ("kaiwudb", "postgresql") and proto not in ("pg", "postgresql", "postgres"):
        raise SystemExit(f"protocol {protocol!r} not supported for {db}; use pg/postgresql")
    if key in ("tidb", "mysql") and proto not in ("mysql", "mariadb", "tidb"):
        raise SystemExit(f"protocol {protocol!r} not supported for {db}; use mysql")
    if key == "tdengine" and proto not in ("taos", "tdengine"):
        raise SystemExit(f"protocol {protocol!r} conflicts with db {db!r}")
    return preset


def generate(args: argparse.Namespace) -> str:
    preset = resolve_preset(args.db, args.protocol)
    endpoints = parse_endpoints(args.endpoints)
    duration = parse_duration(args.duration)
    database = args.database or preset.default_db
    user = args.user or preset.default_user
    password = args.password if args.password is not None else preset.default_password
    process_name = args.process_name or preset.process_name
    scene = args.scene.lower()
    ha = args.ha
    cycle_sec = args.cycle_interval_sec
    if cycle_sec <= 0:
        cycle_sec = max(60, min(120, duration // 5))

    if scene == "sysbench":
        driver = build_sysbench_driver(preset, ha)
        governor = """enabled: true
    targetTps: 200
    adjustIntervalSec: 30
    minThinkMultiplier: 0.85
    maxThinkMultiplier: 1.15"""
    elif scene == "tpcc":
        driver = build_tpcc_driver(preset)
        governor = """enabled: true
    nopmLimitPerWarehouse: 12.86
    adjustIntervalSec: 10"""
    elif scene == "tsbs":
        driver = build_tsbs_driver(preset, user, password, database)
        governor = "enabled: false"
    else:
        raise SystemExit(f"unsupported --scene {args.scene!r}; use sysbench|tpcc|tsbs")

    chaos = build_chaos(
        ha,
        endpoints,
        process_name,
        args.chaos_mode,
        cycle_sec,
        args.recover_command,
        args.ssh_user,
        args.ssh_port,
        args.use_sql_port,
        args.db.strip().lower(),
        args.kwbase_home,
    )
    phases = build_phases(duration, ha)
    snap = build_snapshot_verify(scene, ha)
    # PG family defaults to driver multi-host; MySQL/TiDB use per-node round-robin.
    default_jdbc_mode = (
        "multi-host" if "postgresql" in preset.jdbc_driver.lower() else "per-node"
    )
    jdbc_mode = (args.jdbc_mode or default_jdbc_mode).strip().lower()
    connections = build_connections(
        endpoints, preset, database, user, password, jdbc_mode=jdbc_mode
    )
    if jdbc_mode == "multi-host" and "postgresql" in preset.jdbc_driver.lower():
        strategy = "multi-host"
    elif len(endpoints) > 1:
        strategy = "round-robin"
    else:
        strategy = "failover"
    name = args.name or f"{scene}-{args.db}-{'ha' if ha else 'load'}"

    header = f"""# Auto-generated by habench-generate-config
# db={args.db} protocol={args.protocol or 'pg'} scene={scene} ha={ha} duration={duration}s
# endpoints={args.endpoints}
#
# Run (from target/run after mvn package):
#   ./runExperiment.sh {args.out_hint}
#
experiment:"""

    body = f"""
  name: {name}
  driver:
    {driver}
  governor:
    {governor}
  phases:
    {phases}
  chaos:
{indent_block(chaos, 4)}
  {snap}
  connectionStrategy: {strategy}
  connectionRetries: 5
  connectionRetryDelayMs: 2000
  connections:
{indent_block(connections, 4)}
"""
    return header + body


def main(argv: Optional[Sequence[str]] = None) -> int:
    p = argparse.ArgumentParser(
        description="Generate habench experiment YAML from test parameters"
    )
    p.add_argument(
        "--db",
        required=True,
        help="Database product: kaiwudb|postgresql|tdengine|tidb|mysql",
    )
    p.add_argument(
        "--protocol",
        default="auto",
        help="Wire protocol hint (pg / mysql / auto). Default: auto (match --db)",
    )
    p.add_argument(
        "--jdbc-mode",
        default="",
        choices=["", "multi-host", "per-node"],
        help="PG: multi-host (default); TiDB/MySQL: per-node (default)",
    )
    p.add_argument(
        "--endpoints",
        required=True,
        help="Comma-separated host:port list, e.g. 10.0.0.1:26267,10.0.0.2:26268",
    )
    p.add_argument("--duration", required=True, help="Test duration, e.g. 10m, 600s, 1h")
    p.add_argument(
        "--scene",
        default="sysbench",
        choices=["sysbench", "tpcc", "tsbs"],
        help="Workload scene",
    )
    p.add_argument(
        "--ha",
        default="false",
        choices=["true", "false", "yes", "no", "1", "0"],
        help="Enable HA fault injection",
    )
    p.add_argument(
        "--chaos-mode",
        default="auto",
        choices=["auto", "chaosblade", "docker", "noop"],
        help="Chaos backend when --ha true (auto→chaosblade)",
    )
    p.add_argument("--database", default="", help="JDBC database / catalog name")
    p.add_argument("--user", default="", help="DB user override")
    p.add_argument("--password", default=None, help="DB password override")
    p.add_argument("--process-name", default="", help="ChaosBlade process name")
    p.add_argument("--recover-command", default="", help="Command to restart killed process")
    p.add_argument(
        "--kwbase-home",
        default="/data/fyx/kaiwudb",
        help="On each kaiwudb host: directory containing ./kwbase (for HA recover). "
        "Must exist on DB hosts (e.g. /data/fyx/kaiwudb).",
    )
    p.add_argument("--ssh-user", default="root", help="SSH user for remote ChaosBlade (default: root)")
    p.add_argument("--ssh-port", type=int, default=22, help="SSH port for remote ChaosBlade (default: 22)")
    p.add_argument(
        "--use-sql-port",
        default="false",
        choices=["true", "false", "yes", "no", "1", "0"],
        help="Resolve kill target PID via sqlPort on remote host (default: false, use processName)",
    )
    p.add_argument("--cycle-interval-sec", type=int, default=0, help="HA fault cycle seconds")
    p.add_argument("--name", default="", help="experiment.name")
    p.add_argument("-o", "--out", default="", help="Write YAML to this path (default: stdout)")
    args = p.parse_args(argv)
    args.ha = args.ha in ("true", "yes", "1")
    args.use_sql_port = args.use_sql_port in ("true", "yes", "1")
    args.out_hint = args.out if args.out else "profiles/<generated>.yaml"

    text = generate(args)
    if args.out:
        path = Path(args.out)
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")
        print(f"wrote {path}", file=sys.stderr)
    else:
        sys.stdout.write(text)
        if not text.endswith("\n"):
            sys.stdout.write("\n")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
