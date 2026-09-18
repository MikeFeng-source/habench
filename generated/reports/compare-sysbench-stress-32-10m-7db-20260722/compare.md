# 跨库性能对比报告

- **生成时间**：2026-07-22 17:19:37 +0800
- **样本数**：7

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 TPS | 平均 TPS | 平均 SQL ops/s | 峰值 SQL ops/s | SELECT/INSERT/UPDATE/DELETE avg | 延迟 Max avg/peak ms | 语句条数 | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| PostgreSQL | PostgreSQL | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:5432 | 8.2 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 2949.2 | 1086.2 | — | — | —/—/—/— | —/— | 0 | 峰值 TPS 2949.2 · 平均 TPS 1086.2 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-postgresql-stress-32-10m-20260722101652/report.html) |
| MySQL | MySQL | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:3306 | 17.8 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1360.2 | 746.0 | 684.7 | 1557.0 | 254.7/144.3/190.0/95.7 | 450.3/1107.7 | 0 | 峰值 TPS 1360.2 · 平均 TPS 746.0 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-mysql-stress-32-10m-20260722110441/report.html) |
| TiDB | TiDB | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 | 11.1 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1323.5 | 771.0 | 698.0 | 1526.5 | 259.4/147.6/193.6/97.4 | 425.0/1399.0 | 0 | 峰值 TPS 1323.5 · 平均 TPS 771.0 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-tidb-stress-32-10m-20260722115259/report.html) |
| KaiwuDB | KaiwuDB | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | 37.4 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 2412.3 | 907.4 | 833.9 | 2739.7 | 308.0/180.7/229.7/115.5 | 1736.2/19990.0 | 0 | 峰值 TPS 2412.3 · 平均 TPS 907.4 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-kaiwudb-stress-32-10m-20260722140619/report.html) |
| OceanBase | OceanBase | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 | 10.4 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1343.4 | 745.0 | 705.1 | 1519.1 | 262.3/148.9/195.4/98.5 | 441.1/1177.3 | 0 | 峰值 TPS 1343.4 · 平均 TPS 745.0 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-oceanbase-stress-32-10m-20260722135328/report.html) |
| CockroachDB | CockroachDB | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:26367, 10.110.105.76:26368, 10.110.105.77:26369 | 20.9 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 2792.9 | 1093.5 | 1018.0 | 3210.4 | 373.1/226.7/278.3/139.9 | 844.1/2854.5 | 0 | 峰值 TPS 2792.9 · 平均 TPS 1093.5 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-cockroachdb-stress-32-10m-20260722150721/report.html) |
| Yugabyte | YugabyteDB | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:5433, 10.110.105.76:5433, 10.110.105.77:5433 | 38.2 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1529.6 | 930.0 | 880.5 | 1696.8 | 324.6/191.1/242.7/122.1 | 757.1/2718.0 | 0 | 峰值 TPS 1529.6 · 平均 TPS 930.0 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-yugabyte-stress-32-10m-20260722161150/report.html) |

## 说明

- **峰值 / 平均 TPS**：压力报告取窗口 max/avg；稳态/HA 报告若无窗口则回退到 RTO 基线。
- **SQL ops / 延迟**：来自单库 `driver_sql.json`（或报告内发压端 SQL 指标表）；mixed OLTP 时常 SQL ops > TPS。
- **语句条数**：来自单库 `statements.json`（发压端 JDBC 归一化语句）；无 sidecar 时为 0。
- **初始化**：PREPARING 时长与灌数规模（来自单库报告）。

## TPS 叠加图（相对时间对齐）

![TPS overlay](./tps_overlay.png)

## 语句统计（各库 Top by 平均延迟）

各输入目录均无 `statements.json`（或为空）。请确认实验结束时 UI 已保留 `/api/driver/statements`，且单库 `generate_ha_report.py` 写出了 sidecar。

## 单库报告索引

1. **PostgreSQL** — `sysbench-postgresql-stress-32-10m-20260722101652` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-postgresql-stress-32-10m-20260722101652/report.md
2. **MySQL** — `sysbench-mysql-stress-32-10m-20260722110441` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-mysql-stress-32-10m-20260722110441/report.md
3. **TiDB** — `sysbench-tidb-stress-32-10m-20260722115259` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-tidb-stress-32-10m-20260722115259/report.md
4. **KaiwuDB** — `sysbench-kaiwudb-stress-32-10m-20260722140619` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-kaiwudb-stress-32-10m-20260722140619/report.md
5. **OceanBase** — `sysbench-oceanbase-stress-32-10m-20260722135328` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-oceanbase-stress-32-10m-20260722135328/report.md
6. **CockroachDB** — `sysbench-cockroachdb-stress-32-10m-20260722150721` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-cockroachdb-stress-32-10m-20260722150721/report.md
7. **Yugabyte** — `sysbench-yugabyte-stress-32-10m-20260722161150` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-yugabyte-stress-32-10m-20260722161150/report.md
