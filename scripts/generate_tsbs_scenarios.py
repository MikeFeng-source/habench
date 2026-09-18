#!/usr/bin/env python3
"""Generate TSBS scenario YAML profiles (write + read) for formal timeseries DBs."""

from __future__ import annotations

import argparse
from pathlib import Path
from textwrap import dedent

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "generated" / "compare" / "tsbs-scenarios"

SCENARIOS = {
    1: dict(scale=100, start="2016-01-01T00:00:00Z", end="2016-02-01T00:00:00Z"),
    2: dict(scale=4000, start="2016-01-01T00:00:00Z", end="2016-01-05T00:00:00Z"),
    3: dict(scale=100_000, start="2016-01-01T00:00:00Z", end="2016-01-01T03:00:00Z"),
    4: dict(scale=1_000_000, start="2016-01-01T00:00:00Z", end="2016-01-01T00:03:00Z"),
}

DBS = {
    "kaiwudb": dict(
        target="kaiwudb2.0",
        properties="props.cluster.local",
        strategy="multi-host",
        driver="org.postgresql.Driver",
        url="jdbc:postgresql://10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269/defaultdb?sslmode=disable&loadBalanceHosts=true&targetServerType=any",
        user="root",
        password='""',
        partition="true",
    ),
    "tdengine": dict(
        target="TDengine",
        properties="props.tdengine.local",
        strategy="failover",
        driver="com.taosdata.jdbc.TSDBDriver",
        url="jdbc:TAOS-WS://10.110.105.75:6042/",
        user="root",
        password="taosdata",
        partition="false",
    ),
    "iotdb": dict(
        target="iotdb",
        properties="props.iotdb.local",
        strategy="failover",
        driver="org.apache.iotdb.jdbc.IoTDBDriver",
        url="jdbc:iotdb://10.110.105.75:6667/",
        user="root",
        password="root",
        partition="false",
    ),
    "influxdb": dict(
        target="influxdb",
        properties="props.influxdb.local",
        strategy="failover",
        driver="",
        url="http://10.110.105.75:8181",
        user='""',
        password='""',
        partition="false",
    ),
}

QUERY_TYPES = [
    "single-groupby-1-1-1",
    "double-groupby-1",
    "cpu-max-all-1",
    "high-cpu-1",
    "lastpoint",
    "groupby-orderby-limit",
]


def render(db: str, scenario: int, mode: str) -> str:
    s = SCENARIOS[scenario]
    meta = DBS[db]
    run_queries = mode == "read"
    query_lines = ""
    if run_queries:
        qt = QUERY_TYPES[(scenario - 1) % len(QUERY_TYPES)]
        query_lines = dedent(
            f"""
              runQueries: true
              queryType: {qt}
              queryCount: 30
            """
        ).rstrip()
    else:
        query_lines = "      runQueries: false"
    name = f"tsbs-{db}-scenario-{scenario}-{mode}"
    driver_yaml = ""
    if meta["driver"]:
        driver_yaml = f'      driver: {meta["driver"]}\n'
    return dedent(
        f"""
        # TSBS scenario {scenario} ({mode}) — {db}
        # scale={s["scale"]} window={s["start"]} → {s["end"]}
        experiment:
          name: {name}
          driver:
            type: tsbs
            propertiesFile: {meta["properties"]}
            tsbs:
              target: {meta["target"]}
              useCase: cpu-only
              scale: {s["scale"]}
              seed: 123
              timestampStart: "{s["start"]}"
              timestampEnd: "{s["end"]}"
              logInterval: "10s"
              orderQuantity: 10
              columns: 10
              insertType: insert
              generateData: true
              workers: 10
              batchSize: 1000
              reportingPeriodSec: 10
              doCreateDb: true
              dbName: benchmark
              user: {meta["user"]}
              password: {meta["password"]}
              partition: {meta["partition"]}
        {query_lines}
          governor:
            enabled: false
          phases:
            warmingUpSec: 60
            steadySec: 300
            postSteadySec: 30
          chaos:
            enabled: false
            mode: noop
          snapshot:
            enabled: false
          verify:
            enabled: false
          report:
            enabled: true
          connectionStrategy: {meta["strategy"]}
          connections:
            - name: db-n1
              url: {meta["url"]}
        {driver_yaml}      user: {meta["user"]}
              password: {meta["password"]}
              role: primary
        """
    ).lstrip()


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, default=OUT)
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    for db in DBS:
        for scenario in SCENARIOS:
            for mode in ("write", "read"):
                path = args.out / f"tsbs-{db}-scenario-{scenario}-{mode}.yaml"
                path.write_text(render(db, scenario, mode), encoding="utf-8")
                print(path)


if __name__ == "__main__":
    main()
