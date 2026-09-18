# Lab run suites

Internal / lab long-run drivers for formal compare matrices and multi-DB stress.
They assume lab JDBC endpoints, optional cgroup profiles, and write under
`generated/reports/` / `generated/batch/` (gitignored).

These scripts are **not** required to build or run habench for a single target.

## Common entry points

| Script | Role |
|--------|------|
| `run-a-suite-mock.sh` / `a-suite-quick-check.py` | Connectivity + report pipeline without schema load |
| `run-a1.sh` … `run-a5.sh` / `run-a-suite.sh` | Formal matrix A1–A5 |
| `run-a-matrix-all.sh` / `run-a-matrix-smoke.sh` | Batch / short smoke over the matrix |
| `run-7db-sysbench-*.sh` / `run-*-tpcc-*.sh` | Multi-DB stress |
| `run-tsbs-*.sh` | TSBS write / HA profiles |
| `manual-run-7db-sysbench-1h.sh` | Interactive multi-DB sysbench |

Profiles and fixtures used by these runners live under `generated/compare/`.
