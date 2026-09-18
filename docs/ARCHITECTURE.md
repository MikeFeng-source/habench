# habench Architecture

This document is the source of truth for module layout and the HA experiment
lifecycle. Code comments that refer to `ARCHITECTURE.md` mean this file.

## 1. Product identity

| Item | Value |
|------|--------|
| Name | habench |
| Maven | `com.github.habench:habench` |
| JAR | `habench.jar` |
| Entry | `com.github.habench.Habench` |
| License | Apache License 2.0 (see `LICENSE`, `NOTICE`, [LICENSING.md](LICENSING.md)) |
| Runtime | JDK 11+ |
| UI | Embedded Jetty 9 + React (webpack bundle under `ui/`) |
| Scope | Generic JDBC HA / load tool for **single-node or multi-node** targets |

habench owns the experiment orchestration, Sysbench/TSBS drivers, chaos, verify,
and UI. The in-process TPC-C timed driver is one workload among several; see
[LICENSING.md](LICENSING.md) for heritage notes (not product identity).

## 2. Package map

```
com.github.habench
├── Habench                 # --serve / --experiment entry
├── bench
│   ├── spi                     # LoadDriver, LoadContext, HaQuiesceable
│   ├── tpcc                    # Classic TPC-C + loader
│   ├── sysbench                # JDBC OLTP mix
│   ├── tsbs                    # In-process TSBS generate/load + query suite
│   ├── governor                # Rate / NOPM governors
│   └── util                    # JDBC endpoints, metrics bridges
├── control
│   ├── experiment              # YAML-mapped config model
│   ├── orchestrator            # ExperimentOrchestrator lifecycle
│   ├── chaos                   # Docker / ChaosBlade / command
│   ├── ha                      # RecoveryDetector, insert-HA support
│   ├── verify                  # Snapshots + ConsistencyVerifier
│   └── preflight               # Dependency checks before load
├── metric                      # Gauges + TimeSeriesStore
├── ui                          # Jetty server + REST servlets
└── report                      # Experiment report writer
```

Front-end sources: `src/main/ui/` (built to `src/main/ui/dist`, packaged as `ui/`).

## 3. Runtime modes

1. **UI process** — `Habench --serve`  
   Starts Jetty, metrics recorder, and can start experiments in-process via
   `/api/experiments/start` or `/api/experiments/start-yaml`.

2. **CLI experiment** — `Habench --experiment <yaml>`  
   Runs orchestration in a standalone JVM. When `HABENCH_UI_URL` points at a
   live UI, `UiIngestClient` pushes metrics and experiment state over HTTP so the
   browser can show realtime charts without sharing a JVM.
   Optional `HABENCH_EXPERIMENT_IN_UI=1` still submits into the UI process.

TPC-C / Sysbench / TSBS are started as `LoadDriver`s inside an experiment.

## 4. Chaos

### 4.1 Modes (`chaos.mode`)

| Mode | Behavior |
|------|----------|
| `noop` | Record inject timestamp only (synthetic recovery) |
| `command` | Run a configured shell command |
| `docker` | Stop/kill/recover containers; optional auto-start sample compose |
| `chaosblade` | Create ChaosBlade experiments (local or remote SSH) |

### 4.2 Docker

Optional sample targets: `habench-db-node1/2/3` from
`deploy/docker/docker-compose.sample-3node.yml` (PostgreSQL on 5432–5434;
override image via `SAMPLE_DB_IMAGE`). Product-specific clusters live under
`deploy/docker/vendor/`. Production use is any JDBC URL you configure.

### 4.3 ChaosBlade scenarios (section 4.5)

Catalog IDs used by `ChaosScenarioCatalog` / UI:

| ID | Description | Reversible |
|----|-------------|------------|
| `kill-db-process` | Kill DB process by name/PID | no |
| `kill-process-by-pid` | Kill by PID list | no |
| `kill-process-by-cmd` | Kill by cmdline match | no |
| `process-stop` | SIGSTOP (resume later) | yes |
| `network-delay` | Latency | yes |
| `network-loss` | Packet loss | yes |
| `network-drop` | Drop port traffic | yes |
| `network-occupy` | Occupy port | yes |
| `cpu-fullload` | CPU stress | yes |

Custom `createArgs` may override the catalog. Cyclic inject/recover is handled
by `ChaosCycleRunner` when configured.

## 5. Experiment lifecycle

Driven by `ExperimentOrchestrator`:

```
CREATED
  → PREPARING      driver.prepare(); optional docker cluster ensure
  → WARMING_UP     governor + driver.start()
  → STEADY         baseline TPS / snapshot / insert accounting
  → FAULT_INJECTING
  → DEGRADED       TPS below degrade ratio (sliding window)
  → RECOVERING     wait until TPS stable above recovery ratio (RTO)
  → STEADY_POST    post window + post snapshot
  → VERIFYING      ConsistencyVerifier (legacy delta or insert-HA audit)
  → COMPLETED | FAILED
```

Timed-only load (`phases.loadDurationSec > 0`) skips the fault path and runs a
fixed-duration load window instead.

### 5.1 RTO

`RecoveryDetector` polls driver TPS (~2s), smooths with a sliding window, and
compares against `phases.degradeTpmRatio` / `recoveryTpmRatio` /
`recoveryStableSec` / `recoveryTimeoutSec` / `degradeDetectTimeoutSec`.

- **Per fault:** `rto_ms = recoveredTs − injectTs` after TPS has stayed in the
  recovery band for `recoveryStableSec`.
- **No dip:** if TPS never falls below the degrade band within
  `degradeDetectTimeoutSec`, `rto_ms = 0`.
- **Cyclic chaos:** measure RTO each inject; report the **worst** cycle (also
  `report.cycle_rto_ms`). Do **not** use first-inject → last-recover wall time.

### 5.2 RPO / consistency

- **Legacy** (mixed Sysbench without insert-only, or TPC-C with
  `accountingHa: false`): snapshot row-count delta vs `verify.maxRowDelta`
  only. Success-count drop is reported as `rpo_requests` and fails only when
  `verify.maxRpoRequests >= 0` and `rpo_requests > maxRpoRequests`
  (default `-1` = not enforced).
- **Accounting HA** (Sysbench insert-only, TSBS write, or
  `verify.accountingHa: true` — including TPC-C HA profiles):  
  `post ≈ baseline + accounted_inserts` per `snapshot.tables`
  (tolerance `maxRowDelta`). TSBS opens the accounting window **before** load
  (finite write burst). TPC-C records monotonic inserts via `TpccAccounting`
  (`bmsql_history` / `bmsql_oorder` / `bmsql_order_line`).

## 6. Drivers

| `driver.type` | Implementation | Notes |
|---------------|----------------|-------|
| `tpcc` | `TpccLoadDriver` | Properties file; NOPM / TPS governors; accounting HA via `TpccAccounting` + `accountingHa` |
| `sysbench` | `SysbenchLoadDriver` | Mix weights; TPS governor; insert-only accounting HA |
| `tsbs` | `TsbsLoadDriver` | Write + query suite (`runQueries`); rows/s governor; default target `postgresql` (optional TDengine / kaiwudb2.0) |

## 7. Metrics & UI API

- In-memory `TimeSeriesStore`, optional `--metrics-store` JSON persistence.
- Representative endpoints:
  - `GET /api/ts/query`
  - `GET /api/status/snapshot`
  - `GET /api/experiments/current` / `GET /api/experiments/status`
  - `POST /api/experiments/start`
  - `POST /api/experiments/start-yaml`
  - `POST /api/metrics/ingest` / `POST /api/experiments/ingest`
  - `GET /api/cluster/ts/query` (optional cluster proxy)

UI listens on `127.0.0.1` by default. Non-loopback bind requires `--token`;
write APIs then need Bearer / `X-Habench-Token`. Experiment YAML via
`start-yaml` is sandboxed under `habench.run.dir` (or
`HABENCH_EXPERIMENT_ROOT`). Remote experiment JVMs push metrics/state to
`/api/metrics/ingest` and `/api/experiments/ingest`.

### React UI pages

| Route | Purpose |
|-------|---------|
| `#/monitor` | 发压监控：SQL / TPS 曲线、概览、驱动图表；**时间范围**仅在此页生效 |
| `#/experiment` | HA 实验：RTO/RPO、阶段时间线、TPS+事件叠加；窗口固定为实验 timeline（无时间范围控件） |
| `#/experiment/config` | YAML / 表单启实验 |
| `#/statements` | JDBC 语句时延统计（经 ingest 汇总） |

**Interrupt detection:** if `/api/experiments/current` still holds a non-terminal
phase but metrics ingest is stale (`UiMetricsHub`), the API rewrites `phase` to
`INTERRUPTED` so the sidebar「实验中」badge clears after a killed CLI JVM.

**Test kind:** snapshot / ingest may include `test_kind` = `steady` | `stress`
(governor limited vs unlimited). Monitor subtitle shows 稳态测试 / 压力测试.

**Overview target:** prefer experiment `environment.connections` or snapshot
`jdbc_endpoints` over UI-local `/api/cluster/config` (which may fall back to a
default PostgreSQL profile and mislabel MySQL runs).

## 8. Preflight

`ExperimentPreflightChecker` validates JDBC connectivity, ChaosBlade presence
(when enabled), TSBS target/use-case constraints, and insert-HA snapshot tables
before load starts.
