#!/usr/bin/env python3
"""Generate TSBS scenario YAML profiles (write + read) for formal timeseries DBs.

Used by matrix A7 (scenarios 1–2 formal) and ad-hoc scenario runs.
"""

from __future__ import annotations

import argparse
import os
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "generated" / "compare" / "tsbs-scenarios"

SCENARIOS = {
    1: dict(scale=100, start="2016-01-01T00:00:00Z", end="2016-02-01T00:00:00Z"),
    2: dict(scale=4000, start="2016-01-01T00:00:00Z", end="2016-01-05T00:00:00Z"),
    3: dict(scale=100_000, start="2016-01-01T00:00:00Z", end="2016-01-01T03:00:00Z"),
    4: dict(scale=1_000_000, start="2016-01-01T00:00:00Z", end="2016-01-01T00:03:00Z"),
}

# Lab endpoints (75/76/77). IoTDB 2.x requires sql_dialect=table.
DBS = {
    "kaiwudb": dict(
        target="kaiwudb2.0",
        properties="props.cluster.local",
        strategy="multi-host",
        driver="org.postgresql.Driver",
        url=(
            "jdbc:postgresql://10.110.105.75:26267,10.110.105.76:26268,"
            "10.110.105.77:26269/defaultdb?sslmode=disable&loadBalanceHosts=true"
            "&targetServerType=any&connectTimeout=2&loginTimeout=2&socketTimeout=30"
        ),
        user="root",
        password="",
        partition=True,
        extra_conns=None,
    ),
    "tdengine": dict(
        target="TDengine",
        properties="props.tdengine.local",
        strategy="failover",
        # Lab taosadapter listens on :6042; Restful works remotely (native :6030 needs FQDN).
        driver="com.taosdata.jdbc.rs.RestfulDriver",
        url="jdbc:TAOS-RS://10.110.105.75:6042/",
        user="root",
        password="taosdata",
        partition=False,
        extra_conns=[
            ("db-n2", "jdbc:TAOS-RS://10.110.105.76:6042/", "replica"),
            ("db-n3", "jdbc:TAOS-RS://10.110.105.77:6042/", "replica"),
        ],
    ),
    "iotdb": dict(
        target="iotdb",
        properties="props.iotdb.local",
        strategy="failover",
        driver="org.apache.iotdb.jdbc.IoTDBDriver",
        # IoTDB JDBC 2.x: use host:port?k=v (not host:port/?k=v). Needs iotdb-jdbc 2.x;
        # 1.3.x rejects sql_dialect and many URL shapes.
        url="jdbc:iotdb://10.110.105.75:6667?sql_dialect=table",
        user="root",
        password="root",
        partition=False,
        extra_conns=[
            ("db-n2", "jdbc:iotdb://10.110.105.76:6667?sql_dialect=table", "standby"),
            ("db-n3", "jdbc:iotdb://10.110.105.77:6667?sql_dialect=table", "standby"),
        ],
    ),
    "influxdb": dict(
        target="influxdb",
        properties="props.influxdb.local",
        strategy="failover",
        driver="",
        url="http://10.110.105.75:8181",
        user="",
        # Prefer INFLUX_TOKEN; else read lab admin-token.txt (ANSI-wrapped create output OK).
        password="",  # filled below after helper
        partition=False,
        extra_conns=None,
    ),
}


def _read_influx_token() -> str:
    env = os.environ.get("INFLUX_TOKEN", "").strip()
    if env:
        return env
    token_file = os.environ.get(
        "INFLUX_TOKEN_FILE",
        "/data/fyx/ssd/influxdb-data/admin-token.txt",
    )
    path = Path(token_file)
    if not path.is_file():
        # Local repo / alternate lab path
        for alt in (
            Path.home() / ".influxdb" / "admin-token.txt",
            ROOT / "generated" / "lab" / "influx-admin-token.txt",
        ):
            if alt.is_file():
                path = alt
                break
        else:
            return ""
    import re

    text = re.sub(r"\x1b\[[0-9;]*m", "", path.read_text(errors="replace"))
    for line in text.splitlines():
        line = line.strip()
        if line.startswith("Token:"):
            return line.split(":", 1)[1].strip()
        if line.startswith("apiv3_"):
            return line
    # Bearer header line fallback
    for line in text.splitlines():
        if "Bearer " in line:
            return line.split("Bearer ", 1)[1].strip()
    return text.strip()


DBS["influxdb"]["password"] = _read_influx_token()

QUERY_TYPES = [
    "single-groupby-1-1-1",
    "double-groupby-1",
    "cpu-max-all-1",
    "high-cpu-1",
    "lastpoint",
    "groupby-orderby-limit",
]


def _yaml_str(value: str) -> str:
    if value == "":
        return '""'
    if any(c in value for c in (":", "#", "{", "}", "[", "]", ",", "&", "*", "?", "|", ">", "!", "%", "@", "`")):
        return '"' + value.replace("\\", "\\\\").replace('"', '\\"') + '"'
    return value


def render(db: str, scenario: int, mode: str) -> str:
    s = SCENARIOS[scenario]
    meta = DBS[db]
    run_queries = mode == "read"
    name = f"tsbs-{db}-scenario-{scenario}-{mode}"
    pw = _yaml_str(meta["password"])
    user = _yaml_str(meta["user"])

    lines: list[str] = [
        f"# TSBS scenario {scenario} ({mode}) — {db}",
        f"# scale={s['scale']} window={s['start']} → {s['end']}",
        f"# matrix: A7 formal (scenarios 1–2); regenerate via scripts/lab/generate_tsbs_scenarios.py",
        "experiment:",
        f"  name: {name}",
        "  driver:",
        "    type: tsbs",
        f"    propertiesFile: {meta['properties']}",
        "    tsbs:",
        f"      target: {meta['target']}",
        "      useCase: cpu-only",
        f"      scale: {s['scale']}",
        "      seed: 123",
        f'      timestampStart: "{s["start"]}"',
        f'      timestampEnd: "{s["end"]}"',
        '      logInterval: "10s"',
        "      orderQuantity: 10",
        "      columns: 10",
        "      insertType: insert",
        "      generateData: true",
        "      workers: 10",
        "      batchSize: 1000",
        "      reportingPeriodSec: 10",
        "      doCreateDb: true",
        "      dbName: benchmark",
        f"      user: {user}",
        f"      password: {pw}",
        f"      partition: {'true' if meta['partition'] else 'false'}",
    ]
    if run_queries:
        qt = QUERY_TYPES[(scenario - 1) % len(QUERY_TYPES)]
        lines.extend(
            [
                "      runQueries: true",
                f"      queryType: {qt}",
                "      queryCount: 30",
            ]
        )
    else:
        lines.append("      runQueries: false")

    lines.extend(
        [
            "  governor:",
            "    enabled: false",
            "  phases:",
            "    warmingUpSec: 60",
            "    steadySec: 300",
            "    postSteadySec: 30",
            "  chaos:",
            "    enabled: false",
            "    mode: noop",
            "  snapshot:",
            "    enabled: false",
            "  verify:",
            "    enabled: false",
            "  report:",
            "    enabled: true",
            "    collectHw: true",
            "    collectHostMetrics: true",
            "    hostSampleIntervalSec: 10",
            f"  connectionStrategy: {meta['strategy']}",
            "  connectionRetries: 5",
            "  connectionRetryDelayMs: 2000",
            "  connections:",
            "    - name: db-n1",
            f"      url: {meta['url']}",
        ]
    )
    if meta["driver"]:
        lines.append(f"      driver: {meta['driver']}")
    lines.extend(
        [
            f"      user: {user}",
            f"      password: {pw}",
            "      role: primary",
            "      failover: on-error",
        ]
    )
    for cname, curl, role in meta.get("extra_conns") or []:
        lines.extend(
            [
                f"    - name: {cname}",
                f"      url: {curl}",
            ]
        )
        if meta["driver"]:
            lines.append(f"      driver: {meta['driver']}")
        lines.extend(
            [
                f"      user: {user}",
                f"      password: {pw}",
                f"      role: {role}",
                "      failover: on-error",
            ]
        )
    lines.append("")
    return "\n".join(lines)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, default=OUT)
    parser.add_argument(
        "--scenario",
        type=int,
        action="append",
        choices=sorted(SCENARIOS),
        help="Limit to scenario N (repeatable); default all 1–4",
    )
    parser.add_argument(
        "--db",
        action="append",
        choices=sorted(DBS),
        help="Limit to db id (repeatable); default all four",
    )
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    scenarios = args.scenario or sorted(SCENARIOS)
    dbs = args.db or list(DBS)
    for db in dbs:
        for scenario in scenarios:
            for mode in ("write", "read"):
                path = args.out / f"tsbs-{db}-scenario-{scenario}-{mode}.yaml"
                path.write_text(render(db, scenario, mode), encoding="utf-8")
                print(path)


if __name__ == "__main__":
    main()
