# 跨库性能对比报告

- **生成时间**：2026-07-22 09:34:19 +0800
- **样本数**：5

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 实验 ID | 结论 | 稳态 TPS | 窗口 avg | 峰值 max | 窗口 min | 错误率 | P99 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| MySQL-unlimited | MySQL/TiDB | `sysbench-mysql-75-unlimited-30m-20260720140458` | 通过 | 375.7 | 372.3 | 399.9 | 322.9 | — | — | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-mysql-75-unlimited-30m-20260720140458_20260720_143354/report.html) |
| PG-unlimited | PostgreSQL | `sysbench-postgresql-75-unlimited-30m-20260720131644` | 通过 | 744.9 | 726.3 | 804.7 | 444.3 | — | — | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-postgresql-75-unlimited-30m-20260720131644_20260720_134531/report.html) |
| MySQL-capped | MySQL/TiDB | `sysbench-mysql-75-30m-20260720124031` | 通过 | 200.7 | 201.0 | 205.2 | 182.9 | — | — | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-mysql-75-30m-20260720124031_20260720_130927/report.html) |
| PG-capped | PostgreSQL | `sysbench-postgresql-75-30m-20260720114124` | 失败 | 203.1 | 201.4 | 203.6 | 188.7 | — | — | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-postgresql-75-30m-20260720114124_20260720_121011/report.html) |
| OceanBase-HA | OceanBase CE | `sysbench-oceanbase-ha-10m-20260716095928` | 失败 | 114.2 | 89.5 | 121.1 | 47.9 | — | — | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-oceanbase-ha-10m-20260716095928/report.html) |

## 说明

- **稳态 TPS**：单库报告中 STEADY 采样基线（RTO 用）；极限/unlimited 场景下应接近窗口 avg。
- **窗口 avg/max/min**：发压侧时序统计（来自单库报告「窗口 TPS 时序」）。
- **错误率 / P99**：单库报告有则展示，无则为 —。

## 单库报告索引

1. **MySQL-unlimited** — `sysbench-mysql-75-unlimited-30m-20260720140458` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-mysql-75-unlimited-30m-20260720140458_20260720_143354/report.md
2. **PG-unlimited** — `sysbench-postgresql-75-unlimited-30m-20260720131644` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-postgresql-75-unlimited-30m-20260720131644_20260720_134531/report.md
3. **MySQL-capped** — `sysbench-mysql-75-30m-20260720124031` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-mysql-75-30m-20260720124031_20260720_130927/report.md
4. **PG-capped** — `sysbench-postgresql-75-30m-20260720114124` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-postgresql-75-30m-20260720114124_20260720_121011/report.md
5. **OceanBase-HA** — `sysbench-oceanbase-ha-10m-20260716095928` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-oceanbase-ha-10m-20260716095928/report.md
