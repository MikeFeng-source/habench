#!/usr/bin/env python3
"""Generate A8 HA consistency 1h YAML profiles (TSBS + sysbench insert-only).

Outputs under generated/compare/a8-ha-1h/
"""
from __future__ import annotations

import os
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "generated" / "compare" / "a8-ha-1h"
REMOTE = "/data/fyx/habenchmark"


def _load_lab_env_file() -> None:
    """Best-effort load config/lab.env into os.environ (no overwrite of existing)."""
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
            k = k.strip()
            v = v.strip().strip("'").strip('"')
            if k and k not in os.environ:
                os.environ[k] = v
        break


def _ob_password_yaml() -> str:
    _load_lab_env_file()
    pw = (os.environ.get("HAB_OB_PASSWORD") or os.environ.get("OB_PASS") or "").strip()
    if not pw:
        return '""'
    return '"' + pw.replace("\\", "\\\\").replace('"', '\\"') + '"'

# 1h load window; ~every 15m kill → ≥2 inject rounds
LOAD = 3600
CYCLE = 900
WARM = 120


def blade_targets(
    process: str,
    port: int,
    script: str,
    hosts=None,
    *,
    process_cmd: str = "",
    omit_process_name: bool = False,
) -> str:
    """Build chaos.bladeTargets.

    IoTDB DataNode is a Java main class — pgrep -x DataNode fails preflight.
    Use omit_process_name=True + process_cmd for JVM-backed processes when
    injectCommand is set (preflight then skips pidof/pgrep -x).
    """
    hosts = hosts or [
        ("10.110.105.75", port),
        ("10.110.105.76", port),
        ("10.110.105.77", port),
    ]
    lines = []
    for host, p in hosts:
        name_line = "" if omit_process_name else f"\n        processName: {process}"
        cmd_line = f"\n        processCmd: {process_cmd}" if process_cmd else ""
        lines.append(
            f"""      - bladeTarget: remote
        targetHost: {host}{name_line}
        sqlPort: {p}{cmd_line}
        injectCommand: "bash {REMOTE}/{script}-inject.sh"
        recoverCommand: "bash {REMOTE}/{script}-recover.sh\""""
        )
    return "\n".join(lines)


def tsbs_yaml(
    name: str,
    *,
    target: str,
    props: str,
    strategy: str,
    connections: str,
    snapshot_table: str,
    process: str,
    port: int,
    script: str,
    hosts=None,
    extra_tsbs: str = "",
    process_cmd: str = "",
    omit_process_name: bool = False,
    target_rows_per_sec: int = 10000,
    workers: int = 8,
) -> str:
    return f"""# A8 HA consistency 1h — {name}
# fault_type: node-process · accountingHa · rpoWindow=per-fault
# matrix: A8 sustained TSBS HA (loopData + governor ~{target_rows_per_sec} rows/s)
experiment:
  name: {name}
  driver:
    type: tsbs
    propertiesFile: {props}
    tsbs:
      target: {target}
      useCase: cpu-only
      scale: 100
      seed: 123
      timestampStart: "2016-01-01T00:00:00Z"
      timestampEnd: "2016-01-02T00:00:00Z"
      generateData: true
      loopData: true
      workers: {workers}
      batchSize: 1000
      reportingPeriodSec: 10
      dbName: benchmark
{extra_tsbs}
      runQueries: false
  governor:
    enabled: true
    targetTps: {target_rows_per_sec}
    adjustIntervalSec: 30
    minThinkMultiplier: 0.85
    maxThinkMultiplier: 1.15
  phases:
    loadDurationSec: {LOAD}
    warmingUpSec: {WARM}
    warmupEarlyExit: false
    steadySec: 0
    postSteadySec: 45
    recoveryStableSec: 30
    recoveryTimeoutSec: 600
    degradeDetectTimeoutSec: 120
    degradeTpmRatio: 0.5
    recoveryTpmRatio: 0.70
    quiesceBeforeFault: false
    quiesceDrainSec: 10
    rpoSettleSec: 15
  chaos:
    enabled: true
    mode: chaosblade
    scenario: kill-db-process
    bladePath: blade
    sshUser: root
    sshPort: 2233
    signal: "9"
    autoDestroy: false
    targetSelection: random
    cycleIntervalSec: {CYCLE}
    cycleCount: 0
    # IoTDB ~370GB heap cold start: recover script OK but ss-pid verify can lag; allow 10m.
    recoverVerifyTimeoutSec: 600
    bladeTargets:
{blade_targets(process, port, script, hosts, process_cmd=process_cmd, omit_process_name=omit_process_name)}
  snapshot:
    enabled: true
    tables:
      - {snapshot_table}
  verify:
    enabled: true
    maxRowDelta: 2
    maxRpoRequests: -1
    accountingHa: true
    rpoWindow: per-fault
  report:
    enabled: true
    collectHw: true
    collectHostMetrics: true
    hostSampleIntervalSec: 15
    onFailed: false
  connectionStrategy: {strategy}
  connectionRetries: 8
  connectionRetryDelayMs: 2000
  connections:
{connections}
"""


def sysbench_yaml(
    name: str,
    *,
    props: str,
    strategy: str,
    connections: str,
    process: str,
    port: int,
    script: str,
    hosts=None,
    target_tps: int = 500,
) -> str:
    return f"""# A8 HA consistency 1h — {name}
# fault_type: node-process · sysbench insert-only · accountingHa
# matrix: A8 (distributed HA + insert accounting)
experiment:
  name: {name}
  driver:
    type: sysbench
    propertiesFile: {props}
    sysbench:
      tables: 4
      tableSize: 10000
      threads: 32
      reportIntervalSec: 10
      rangeSize: 100
      recreateSchema: true
      tablePrefix: sbtest
      mix:
        pointSelect: 0
        simpleRange: 0
        sumRange: 0
        orderRange: 0
        distinctRange: 0
        indexUpdate: 0
        nonIndexUpdate: 0
        delete: 0
        insert: 100
  governor:
    enabled: true
    targetTps: {target_tps}
    adjustIntervalSec: 30
    minThinkMultiplier: 0.85
    maxThinkMultiplier: 1.15
  phases:
    loadDurationSec: {LOAD}
    warmingUpSec: {WARM}
    warmupEarlyExit: false
    steadySec: 0
    postSteadySec: 45
    recoveryStableSec: 30
    recoveryTimeoutSec: 360
    degradeTpmRatio: 0.5
    recoveryTpmRatio: 0.70
    degradeDetectTimeoutSec: 120
    quiesceBeforeFault: false
    quiesceDrainSec: 10
    rpoSettleSec: 15
  chaos:
    enabled: true
    mode: chaosblade
    scenario: kill-db-process
    bladePath: blade
    sshUser: root
    sshPort: 2233
    signal: "9"
    autoDestroy: false
    targetSelection: random
    cycleIntervalSec: {CYCLE}
    faultDurationSec: {CYCLE}
    cycleCount: 0
    recoverVerifyTimeoutSec: 180
    bladeTargets:
{blade_targets(process, port, script, hosts)}
  snapshot:
    enabled: true
    tables:
      - sbtest1
      - sbtest2
      - sbtest3
      - sbtest4
  verify:
    enabled: true
    maxRowDelta: 2
    maxRpoRequests: -1
    accountingHa: true
    rpoWindow: per-fault
  report:
    enabled: true
    collectHw: true
    collectHostMetrics: true
    hostSampleIntervalSec: 15
    onFailed: false
  connectionStrategy: {strategy}
  connectionRetries: 5
  connectionRetryDelayMs: 2000
  connections:
{connections}
"""


# socketTimeout=180: RPO COUNT(*) under sustained TSBS can exceed 30s when writers just quiesced.
KW_CONN = """    - name: cluster
      url: jdbc:postgresql://10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269/defaultdb?sslmode=disable&loadBalanceHosts=true&targetServerType=any&connectTimeout=2&loginTimeout=2&socketTimeout=180
      driver: org.postgresql.Driver
      user: root
      password: ""
      role: primary
      failover: on-error"""

# Match A7 / lab taos-jdbcdriver-3.2.11: REST on :6042 (WS URL has no suitable driver).
TD_CONN = """    - name: db-n1
      url: jdbc:TAOS-RS://10.110.105.75:6042/
      driver: com.taosdata.jdbc.rs.RestfulDriver
      user: root
      password: taosdata
      role: primary
      failover: on-error
    - name: db-n2
      url: jdbc:TAOS-RS://10.110.105.76:6042/
      driver: com.taosdata.jdbc.rs.RestfulDriver
      user: root
      password: taosdata
      role: replica
      failover: on-error
    - name: db-n3
      url: jdbc:TAOS-RS://10.110.105.77:6042/
      driver: com.taosdata.jdbc.rs.RestfulDriver
      user: root
      password: taosdata
      role: replica
      failover: on-error"""

IOTDB_CONN = """    - name: db-n1
      url: jdbc:iotdb://10.110.105.75:6667?sql_dialect=table
      driver: org.apache.iotdb.jdbc.IoTDBDriver
      user: root
      password: root
      role: primary
      failover: on-error
    - name: db-n2
      url: jdbc:iotdb://10.110.105.76:6667?sql_dialect=table
      driver: org.apache.iotdb.jdbc.IoTDBDriver
      user: root
      password: root
      role: standby
      failover: on-error
    - name: db-n3
      url: jdbc:iotdb://10.110.105.77:6667?sql_dialect=table
      driver: org.apache.iotdb.jdbc.IoTDBDriver
      user: root
      password: root
      role: standby
      failover: on-error"""

def ob_conn_block() -> str:
    """OceanBase JDBC block; password from config/lab.env (HAB_OB_PASSWORD)."""
    pw = _ob_password_yaml()
    return f"""    - name: db-n1
      url: jdbc:mysql://10.110.105.75:2881/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&useUnicode=true&characterEncoding=utf-8&connectTimeout=2000&socketTimeout=120000
      driver: com.mysql.cj.jdbc.Driver
      user: root@sys
      password: {pw}
      role: primary
      failover: on-error
    - name: db-n2
      url: jdbc:mysql://10.110.105.76:2881/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&useUnicode=true&characterEncoding=utf-8&connectTimeout=2000&socketTimeout=120000
      driver: com.mysql.cj.jdbc.Driver
      user: root@sys
      password: {pw}
      role: replica
      failover: on-error
    - name: db-n3
      url: jdbc:mysql://10.110.105.77:2881/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&useUnicode=true&characterEncoding=utf-8&connectTimeout=2000&socketTimeout=120000
      driver: com.mysql.cj.jdbc.Driver
      user: root@sys
      password: {pw}
      role: replica
      failover: on-error"""


TIDB_CONN = """    - name: db-n1
      url: jdbc:mysql://10.110.105.75:4000/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&tcpKeepAlive=true&connectTimeout=2000&socketTimeout=120000
      driver: com.mysql.cj.jdbc.Driver
      user: root
      password: ""
      role: primary
      failover: on-error
    - name: db-n2
      url: jdbc:mysql://10.110.105.76:4000/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&tcpKeepAlive=true&connectTimeout=2000&socketTimeout=120000
      driver: com.mysql.cj.jdbc.Driver
      user: root
      password: ""
      role: replica
      failover: on-error
    - name: db-n3
      url: jdbc:mysql://10.110.105.77:4000/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&tcpKeepAlive=true&connectTimeout=2000&socketTimeout=120000
      driver: com.mysql.cj.jdbc.Driver
      user: root
      password: ""
      role: replica
      failover: on-error"""

CRDB_CONN = """    - name: cluster
      url: jdbc:postgresql://10.110.105.75:26367,10.110.105.76:26368,10.110.105.77:26369/defaultdb?sslmode=disable&loadBalanceHosts=true&targetServerType=any&connectTimeout=2&loginTimeout=2&socketTimeout=300
      driver: org.postgresql.Driver
      user: habench
      password: ""
      role: primary
      failover: on-error"""

YB_CONN = """    - name: db-n1
      url: jdbc:postgresql://10.110.105.75:5433/yugabyte?sslmode=disable&connectTimeout=2&socketTimeout=30
      driver: org.postgresql.Driver
      user: yugabyte
      password: yugabyte
      role: primary
      failover: on-error
    - name: db-n2
      url: jdbc:postgresql://10.110.105.76:5433/yugabyte?sslmode=disable&connectTimeout=2&socketTimeout=30
      driver: org.postgresql.Driver
      user: yugabyte
      password: yugabyte
      role: replica
      failover: on-error
    - name: db-n3
      url: jdbc:postgresql://10.110.105.77:5433/yugabyte?sslmode=disable&connectTimeout=2&socketTimeout=30
      driver: org.postgresql.Driver
      user: yugabyte
      password: yugabyte
      role: replica
      failover: on-error"""


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    files = {
        "tsbs-iotdb-ha-1h.yaml": tsbs_yaml(
            "tsbs-iotdb-ha-1h",
            target="iotdb",
            props="props.iotdb.local",
            strategy="failover",
            connections=IOTDB_CONN,
            snapshot_table="benchmark.cpu",
            process="DataNode",
            port=6667,
            script="iotdb",
            # JVM main class — omit processName so preflight skips pgrep -x
            process_cmd="org.apache.iotdb.db.service.DataNode",
            omit_process_name=True,
            extra_tsbs='      doCreateDb: true\n      user: root\n      password: root',
        ),
        "tsbs-tdengine-ha-1h.yaml": tsbs_yaml(
            "tsbs-tdengine-ha-1h",
            target="TDengine",
            props="props.tdengine.local",
            strategy="failover",
            connections=TD_CONN,
            snapshot_table="benchmark.cpu",
            process="taosd",
            port=6030,
            script="tdengine",
            extra_tsbs='      user: root\n      password: taosdata',
        ),
        "tsbs-kaiwudb-ha-1h.yaml": tsbs_yaml(
            "tsbs-kaiwudb-ha-1h",
            target="kaiwudb2.0",
            props="props.cluster.local",
            strategy="multi-host",
            connections=KW_CONN,
            # Must match tsbs.dbName (benchmark) — not smoke fixture tsbs_benchmark.
            snapshot_table="benchmark.cpu",
            process="kwbase",
            port=26267,
            script="kaiwudb",
            hosts=[
                ("10.110.105.75", 26267),
                ("10.110.105.76", 26268),
                ("10.110.105.77", 26269),
            ],
            extra_tsbs='      user: root\n      password: ""',
        ),
        "sysbench-kaiwudb-ha-1h-q500.yaml": sysbench_yaml(
            "sysbench-kaiwudb-ha-1h-q500",
            props="props.cluster.local",
            strategy="multi-host",
            connections=KW_CONN,
            process="kwbase",
            port=26267,
            script="kaiwudb",
            hosts=[
                ("10.110.105.75", 26267),
                ("10.110.105.76", 26268),
                ("10.110.105.77", 26269),
            ],
        ),
        "sysbench-oceanbase-ha-1h-q500.yaml": sysbench_yaml(
            "sysbench-oceanbase-ha-1h-q500",
            props="props.oceanbase.local",
            strategy="round-robin",
            connections=ob_conn_block(),
            process="observer",
            port=2881,
            script="oceanbase",
        ),
        "sysbench-tidb-ha-1h-q500.yaml": sysbench_yaml(
            "sysbench-tidb-ha-1h-q500",
            props="props.tidb.local",
            strategy="round-robin",
            connections=TIDB_CONN,
            process="tidb-server",
            port=4000,
            script="tidb",
        ),
        "sysbench-cockroachdb-ha-1h-q500.yaml": sysbench_yaml(
            "sysbench-cockroachdb-ha-1h-q500",
            props="props.postgresql.local",
            strategy="multi-host",
            connections=CRDB_CONN,
            process="cockroach",
            port=26367,
            script="cockroachdb",
            hosts=[
                ("10.110.105.75", 26367),
                ("10.110.105.76", 26368),
                ("10.110.105.77", 26369),
            ],
        ),
        "sysbench-yugabyte-ha-1h-q500.yaml": sysbench_yaml(
            "sysbench-yugabyte-ha-1h-q500",
            props="props.postgresql.local",
            strategy="failover",
            connections=YB_CONN,
            process="yb-tserver",
            port=5433,
            script="yugabyte",
        ),
    }
    for name, body in files.items():
        path = OUT / name
        path.write_text(body, encoding="utf-8")
        print(f"wrote {path}")
    readme = OUT / "README.md"
    readme.write_text(
        """# A8 HA consistency · 1h

Distributed only · node-process kill · business RTO · insert/TSBS accounting RPO.

| Job | Workload |
|-----|----------|
| tsbs-iotdb/tdengine/kaiwudb-ha-1h | sustained TSBS (loopData) @ ~10k rows/s + HA |
| sysbench-kaiwudb-ha-1h-q500 | insert-only + HA |
| sysbench-oceanbase/tidb/cockroachdb/yugabyte-ha-1h-q500 | insert-only + HA |

```bash
python3 scripts/lab/generate_a8_ha_1h.py
./scripts/lab/run-a8.sh --dry-run
./scripts/lab/run-a8.sh
```
""",
        encoding="utf-8",
    )
    print(f"wrote {readme}")


if __name__ == "__main__":
    main()
