# Lab run suites

Internal / lab long-run drivers for formal compare matrices and multi-DB stress.
They assume lab JDBC endpoints, optional cgroup profiles, and write under
`generated/reports/` / `generated/batch/` (gitignored).

These scripts are **not** required to build or run habench for a single target.

## Common entry points

| Script | Role |
|--------|------|
| `run-a-suite-mock.sh` / `a-suite-quick-check.py` | Connectivity + report pipeline without schema load |
| `run-a1.sh` … `run-a7.sh` / `run-a-suite.sh` | Formal matrix A1–A7（`a7` = TSBS 场景 1–2 × 4 时序库） |
| `run-a4-a5-serial.sh` / `run-a6-after-a5.sh` | A4→A5(→A6) serial; or chain A6 after running A5 |
| `run-a-matrix-all.sh` / `run-a-matrix-smoke.sh` | Batch / short smoke over A1–A6；`--formal` = lock+preflight+gates+cgroup rollback |
| `run-bench-flow.sh` | End-to-end one-suite formal path（对齐 `docs/database-bench.excalidraw`） |
| `lib/bench-flow-common.sh` | Lab lock、preflight、L2-lite report gate helpers |
| `run-7db-sysbench-*.sh` / `run-*-tpcc-*.sh` | Multi-DB stress |
| `run-matrix-gap-serial.sh` | Regen 128-30m/32-2h compares + gap runs |
| `run-tsbs-write-1h.sh` | **P1/B1** TSBS 写 1h · KW/TD/IoTDB |
| `run-tsbs-*.sh` / `generate_tsbs_scenarios.py` | TSBS HA / 场景 YAML |
| `A6-PLAN.md` / `A7-A9-PLAN.md` | A6 长稳；A7 已接线；A8/A9 计划中 |
| `manual-run-7db-sysbench-1h.sh` | Interactive multi-DB sysbench |

Profiles and fixtures used by these runners live under `generated/compare/`.

| `check-bench-preflight.sh` | Evaluation preflight (data_paths/cgroup/caps; optional `--base`) — see `docs/lab-bench-preflight.md` |
