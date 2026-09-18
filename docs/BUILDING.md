# Building habench

habench is a Maven Java project with a React UI. A single Maven package
run builds the UI (via npm) and the Java artifact.

## Requirements

- **JDK 11+** (aligned with HikariCP 5.x; `maven.compiler.release=11`)
- **Maven 3.x**
- **Node.js + npm** (used automatically during `mvn package` unless `-Dskip.ui=true`)
- Optional: Docker / Podman (sample 3-node chaos compose)
- Optional: ChaosBlade (`chaos.mode: chaosblade` profiles)

## Build (recommended)

From the repository root:

```bash
chmod +x scripts/build.sh   # once
./scripts/build.sh
```

Or directly:

```bash
mvn package
```

This runs `npm ci` + `npm run build` in `src/main/ui`, then compiles Java, runs
unit tests, and writes `target/run/`.

Faster iteration when the UI has not changed:

```bash
mvn -Dskip.ui=true package
# or
SKIP_UI=true ./scripts/build.sh
```

Skip tests:

```bash
mvn -DskipTests package
# or
SKIP_TESTS=true ./scripts/build.sh
```

Smoke tests / CI gate:

```bash
# Recommended PR gate (no live DB): HA/RPO unit tests + L0 + node.env check + package
./scripts/ci-gate.sh
# optional: ./scripts/ci-gate.sh --all-unit
# optional: ./scripts/ci-gate.sh --with-l1-smoke   # needs Docker or SMOKE_JDBC_URL

# Laboratory multi-DB connectivity gate (not perf reports): see docs/GATE-DOCKER.md
# ./scripts/gate/recreate-runner.sh && ./scripts/gate/bootstrap-runner.sh
# ./scripts/gate/up-targets.sh && ./scripts/gate/run-lab-gate.sh --with-targets

# L0 only: vendor fixtures (no cluster)
./scripts/smoke-experiment.sh --l0-only
# or: mvn -Dskip.ui=true \
#       -Dtest=SysbenchVendorHaSmokeTest,TpccVendorHaSmokeTest,TsbsVendorSmokeTest test

# L0 + L1 (Docker or external JDBC)
./scripts/smoke-experiment.sh
# or: mvn -Dskip.ui=true -Psmoke verify
```

- **L0** (runs in default `mvn test`):
  - `SysbenchVendorHaSmokeTest` — `fixtures/sysbench-ha/*` for OceanBase / TiDB / KaiwuDB
    (insert-only accounting HA, ChaosBlade plan, JDBC strategy).
  - `TpccVendorHaSmokeTest` — `fixtures/tpcc-ha/*` for OceanBase / TiDB / KaiwuDB
    (`accountingHa` + `bmsql_history/oorder/order_line`, ChaosBlade plan, JDBC strategy).
  - `TsbsVendorSmokeTest` — `fixtures/tsbs/*` for KaiwuDB (`kaiwudb2.0` + PG multi-host)
    and TDengine (`TDengine` + `jdbc:TAOS-WS`), including loader wiring and accounting table.
- **L1** `ExperimentOrchestratorSmokeIT`: Sysbench, TPC-C (1-warehouse bootstrap), and
  TSBS (`postgresql` target) each with noop chaos against PostgreSQL (Testcontainers,
  or `SMOKE_JDBC_URL` / `SMOKE_JDBC_USER` / `SMOKE_JDBC_PASSWORD`). Without Docker and
  without `SMOKE_JDBC_URL`, the IT is skipped. On Docker Engine 25+, the smoke profile
  forces Docker API 1.44 for Testcontainers compatibility.

## Artifacts

| Path | Purpose |
|------|---------|
| `target/habench.jar` | Main application JAR |
| `target/lib/` | Runtime dependencies |
| `target/run/` | Scripts, SQL, profiles, UI static files |

Main class: `com.github.habench.Habench`.

## Run after build

```bash
./target/run/runUIServer.sh --port 8080
./target/run/runExperiment.sh profiles/experiment-sysbench-ha.example.yaml
```

**Security (phase 1):**

- Default bind is `127.0.0.1` (loopback). Use `--bind 0.0.0.0 --token SECRET` to expose.
- Non-loopback bind **requires** a token; write APIs (`/api/experiments/start*`) need
  `Authorization: Bearer …` or `X-Habench-Token`.
- `start-yaml` only reads YAML under the experiment sandbox (`habench.run.dir`
  / `HABENCH_EXPERIMENT_ROOT`).
- Realtime UI metrics: start the UI first, then `runExperiment.sh` runs a
  **standalone JVM** and ingests series/state into the UI
  (`/api/metrics/ingest`, `/api/experiments/ingest`). Optional
  `HABENCH_EXPERIMENT_IN_UI=1` keeps the old same-process path.

**Always restart** `runUIServer.sh` after `mvn package`.

## Notes

- Copy JDBC props examples when a profile sets `driver.propertiesFile`
  (e.g. `props.postgresql.local.example` → `props.postgresql.local`).
- Optional sample 3-container PostgreSQL layout (ports 5432–5434):
  `src/main/resources/deploy/docker/docker-compose.sample-3node.yml`.
  Product-specific clusters: `deploy/docker/vendor/`.
- Historical Flask install guides are archived at
  [archive/upstream-flask/](archive/upstream-flask/README.md); use this page and
  `runUIServer.sh` for the current Jetty + React UI.
