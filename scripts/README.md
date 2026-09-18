# Scripts

Public / CI entry points live here. Lab long-run matrix suites live under
[`lab/`](lab/) and are optional for day-to-day use of the platform.

## Keep here (product / CI)

| Script / dir | Purpose |
|--------------|---------|
| `build.sh` | Full package (Maven + UI) |
| `ci-gate.sh` / `ci/` | Default CI gate (unit + L0 + package) |
| `smoke-experiment.sh` | Optional L1 Failsafe smoke |
| `check-java.sh` | JDK version check |
| `install-githooks.sh` / `githooks/` | Optional Conventional Commits hook |
| `ha-report/` | Evidence / HA / compare report generators |
| `ha-node/` | HA inject/recover helpers |
| `lab-start/` | Lab DB start wrappers |
| `cgroup/` | cgroup2 resource profiles |
| `gate/` | Lab gate runner |
| `sync-run-scripts.sh` | Copy `runExperiment.sh` / `runUIServer.sh` to `target/run` |

## Lab suites (`lab/`)

Multi-DB, multi-hour formal matrix and stress drivers (A1–A5, 7db sysbench/TPC-C,
TSBS HA, etc.). Require lab endpoints and are **not** part of the default CI path.

```bash
./scripts/lab/run-a-suite-mock.sh --suite a1   # connectivity / report pipeline
./scripts/lab/run-a1.sh                        # formal A1 (needs lab DBs)
```

See [`lab/README.md`](lab/README.md).
