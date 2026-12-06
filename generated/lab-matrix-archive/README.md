# Lab matrix archive（实验室矩阵配套）

本目录只保留 **复现实验所需的配置快照**（YAML / props / batch 元数据）。

**单实验报告与套件对比报告不在本仓库。** 可核验实验档案、对比页与公开报告见 **[dbench.cn](https://dbench.cn)**（`public/reports/`）。

本地跑实验时的报告落盘仍走 gitignored 的 `generated/reports/`；需要归档请发布到 dbench.cn，勿提交到 habench。

| 文件 / 目录 | 内容 |
|-------------|------|
| [A1-A7-SUMMARY.md](./A1-A7-SUMMARY.md) | 各 suite 通过/失败与 batch 指针 |
| [DB-VERSIONS-AND-CONFIG.md](./DB-VERSIONS-AND-CONFIG.md) | 10 类库版本 + JDBC/HTTP 配置 |
| `batches/{a3–a7}/` | `results.tsv` / `SUMMARY.txt` / `report-dirs.txt` |
| `yaml-snapshot/` | TSBS / sysbench / tpcc 关键 YAML（敏感字段已脱敏） |
| `props/` | 实验室 props 副本（password 已脱敏） |

实验室权威产物：`/data/fyx/habench/generated/{batch,reports}/`；站点权威：`dbench.cn/public/reports/`。
