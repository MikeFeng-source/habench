# habench

JDBC 数据库的 **多场景发压 + HA 校验** 工具：用 YAML 编排持续负载（及可选故障注入），
从压力端采集吞吐/错误/RTO/RPO，并通过嵌入式 UI 与结果落盘做报告。

面向自动化测试：同一套引擎覆盖联通冒烟、稳态压测与高可用故障场景；目标库走标准
JDBC，默认可对接 PostgreSQL，也可换驱动指向其他产品。

| | |
|--|--|
| 坐标 | `com.github.habench:habench` |
| 产物 | `habench.jar`（`target/run/` 下脚本可直接跑） |
| 许可 | 平台代码 [Apache-2.0](LICENSE)；内嵌 TPC-C 驱动含 **GPLv2** 历史代码 — **与专有产品合包前须单独法务评估**，见 [LICENSING](docs/LICENSING.md) |
| 发布 | 打 `v*` 标签触发 Release 构建，见 [RELEASING](docs/RELEASING.md) |
| 公开对照 | 实验室矩阵报告与多库对照归档见 **[dbench.cn](https://dbench.cn)**（本仓库是发压/HA 引擎；站点是可核验实验档案） |

## 能做什么

| 方向 | 说明 |
|------|------|
| 多场景发压 | TPC-C / Sysbench 类 OLTP / TSBS 时序写入；YAML 或 UI 选场景启动 |
| 拓扑 | 单节点或多节点 `connections[]`（failover / round-robin / random） |
| 故障（可选） | Docker 停容器、ChaosBlade、自定义命令，或 noop |
| 压力端校验与报告 | 快照 / insert accounting、TPS 恢复测 RTO；UI 实时曲线 + 磁盘结果 |
| UI | 内嵌 Jetty + React 实验配置与概览 |

默认样例为 PostgreSQL（`5432` / `postgres`）。产品或实验室专用 profile / compose
在 `profiles/vendor/`、`deploy/docker/vendor/`。负载统一走 **实验 YAML**
（或实验配置 UI），无独立的经典 `runLoader` / `runBenchmark` 脚本路径。

## Architecture (short)

```
YAML / UI  →  ExperimentOrchestrator
                ├─ LoadDriver (tpcc | sysbench | tsbs)
                ├─ Governor (rate / NOPM)
                ├─ ChaosOrchestrator
                ├─ RecoveryDetector (RTO)
                └─ ConsistencyVerifier (RPO)
             →  TimeSeriesStore + React UI
```

Full detail: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Build

Requirements: **JDK 11+**, **Maven 3**, **Node.js / npm**.

```bash
./scripts/build.sh
# equivalent: mvn package   (runs npm UI build + tests + package)
```

Faster Java-only rebuild: `mvn -Dskip.ui=true package`

Output: `target/habench.jar`, `target/lib/`, `target/run/`.

See [docs/BUILDING.md](docs/BUILDING.md).

CI / day-to-day scripts: [scripts/README.md](scripts/README.md).
Optional multi-DB lab matrices: [scripts/lab/](scripts/lab/).

## Run

### Web UI

```bash
./target/run/runUIServer.sh          # default: bind 127.0.0.1:8080, no token
# open http://127.0.0.1:8080/#/experiment/config
# pages: #/monitor (load + time range) · #/experiment (HA timeline) · #/statements

# Expose on all interfaces (requires token):
./target/run/runUIServer.sh --bind 0.0.0.0 --token 'change-me'
```

### Experiment

```bash
# Realtime charts: start UI first, then run experiment in a *separate* JVM.
# Metrics/timeline are pushed to the UI via /api/metrics/ingest + /api/experiments/ingest.
./target/run/runExperiment.sh profiles/experiment-sysbench-ha.example.yaml

# Without UI: standalone JVM (report on disk only; no live browser metrics)
./target/run/runExperiment.sh profiles/experiment-tpcc-ha.example.yaml

# Legacy: force experiment into the UI JVM
HABENCH_EXPERIMENT_IN_UI=1 ./target/run/runExperiment.sh profiles/...
```

YAML for `start-yaml` (IN_UI mode) must live under `target/run/` (sandbox). Non-loopback UI
write/ingest APIs need `HABENCH_UI_TOKEN` / `--token` (Bearer header).

### Entry point

```bash
java -cp target/habench.jar:target/lib/* \
  com.github.habench.Habench --serve [--port 8080] [--bind 127.0.0.1] [--token SECRET]

java -cp target/habench.jar:target/lib/* \
  com.github.habench.Habench --experiment path/to/experiment.yaml
```

## Example profiles

Under `src/main/resources/profiles/` (copied to `target/run/profiles/`):

- `experiment-sysbench-ha.example.yaml` — HA path (docker chaos sample)
- `experiment-sysbench-pg-local.example.yaml` — single-node PostgreSQL smoke
- `experiment-sysbench-cluster-local.example.yaml` — multi-endpoint (5432–5434)
- `experiment-tpcc-ha.example.yaml`
- `experiment-tsbs-local.example.yaml` — TSBS `postgresql` target
- `experiment-tsbs-tdengine-local.example.yaml`
- `vendor/` — optional product/lab profiles (KaiwuDB, ChaosBlade remotes, …)

JDBC props examples: `props.postgresql.local.example`, `props.cluster.local.example`,
`props.tdengine.local.example`.

## Documentation

| Doc | Topic |
|-----|--------|
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Modules, lifecycle, chaos |
| [docs/BUILDING.md](docs/BUILDING.md) | Build, package, optional `-Psmoke` IT |
| [docs/PROPERTIES.md](docs/PROPERTIES.md) | JDBC properties for TPC-C / shared props files |
| [docs/TimedDriver.md](docs/TimedDriver.md) | TPC-C timed driver internals |
| [docs/LICENSING.md](docs/LICENSING.md) | Apache 2.0 + TPC-C GPLv2; commercial packaging notes |
| [docs/RELEASING.md](docs/RELEASING.md) | Tag / Release checklist |

**habench** is an HA / multi-workload validation platform (YAML experiment
orchestration, Sysbench/TSBS drivers, chaos, verify, Jetty+React UI). Historical
Flask install notes (unrelated to the current UI) live under
[docs/archive/upstream-flask](docs/archive/upstream-flask/). Licensing notes:
[docs/LICENSING.md](docs/LICENSING.md).
