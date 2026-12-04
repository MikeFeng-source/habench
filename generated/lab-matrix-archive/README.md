# Lab matrix archive（从 10.110.105.75 同步）

本目录是 habench 正式矩阵 **A1–A7** 的本地归档（2026-09-29 A7 跑通后整理）。

| 文件 / 目录 | 内容 |
|-------------|------|
| [A1-A7-SUMMARY.md](./A1-A7-SUMMARY.md) | 各 suite 通过/失败与 batch 指针 |
| [DB-VERSIONS-AND-CONFIG.md](./DB-VERSIONS-AND-CONFIG.md) | 10 类库版本 + JDBC/HTTP 配置 |
| `batches/{a3–a7}/` | `results.tsv` / `SUMMARY.txt` / `report-dirs.txt` |
| `compares/{a3,a5,a6,a7}/` | 套件对比 `compare.md` / `html` / overlay |
| `reports-latest/<experiment>/` | 单实验 `report.md` / `html` / `evidence.json` / TPS 图（47 份） |
| `yaml-snapshot/` | TSBS / sysbench / tpcc 关键 YAML（Influx token 已脱敏） |
| `props/` | 实验室 props 副本（password 已脱敏） |

权威仍在实验室：`/data/fyx/habench/generated/{batch,reports}/`。

## A5 full raw (2026-12-01)

A5 Sysbench stress-64-1h 七库报告已从 lab75 **整包回填**到 `reports-latest/`（含 `tps_series.json`、`host_metrics/*/metrics.csv`、驱动 SQL 与主机图）。  
工作副本另见 gitignored 的 `generated/reports/`。拉取说明：`batches/a5/PULL-FULL-20261201.md`。
