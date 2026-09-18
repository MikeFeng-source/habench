# 跨库性能对比报告

- **生成时间**：2026-07-22 14:30:30 +0800
- **样本数**：5

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 TPS | 平均 TPS | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| PostgreSQL | PostgreSQL | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:5432 | 8.2 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 2949.2 | 1086.2 | 峰值 TPS 2949.2 · 平均 TPS 1086.2 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-postgresql-stress-32-10m-20260722101652/report.html) |
| MySQL | MySQL | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:3306 | 17.8 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1360.2 | 746.0 | 峰值 TPS 1360.2 · 平均 TPS 746.0 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-mysql-stress-32-10m-20260722110441/report.html) |
| TiDB | TiDB | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 | 11.1 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1323.5 | 771.0 | 峰值 TPS 1323.5 · 平均 TPS 771.0 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-tidb-stress-32-10m-20260722115259/report.html) |
| KaiwuDB | KaiwuDB | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | 37.4 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 2412.3 | 907.4 | 峰值 TPS 2412.3 · 平均 TPS 907.4 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-kaiwudb-stress-32-10m-20260722140619/report.html) |
| OceanBase | OceanBase | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 | 10.4 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1343.4 | 745.0 | 峰值 TPS 1343.4 · 平均 TPS 745.0 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-oceanbase-stress-32-10m-20260722135328/report.html) |

## 说明

- **峰值 / 平均 TPS**：压力报告取窗口 max/avg；稳态/HA 报告若无窗口则回退到 RTO 基线。
- **初始化**：PREPARING 时长与灌数规模（来自单库报告）。

## TPS 叠加图（相对时间对齐）

![TPS overlay](./tps_overlay.png)

## 单库报告索引

1. **PostgreSQL** — `sysbench-postgresql-stress-32-10m-20260722101652` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-postgresql-stress-32-10m-20260722101652/report.md
2. **MySQL** — `sysbench-mysql-stress-32-10m-20260722110441` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-mysql-stress-32-10m-20260722110441/report.md
3. **TiDB** — `sysbench-tidb-stress-32-10m-20260722115259` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-tidb-stress-32-10m-20260722115259/report.md
4. **KaiwuDB** — `sysbench-kaiwudb-stress-32-10m-20260722140619` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-kaiwudb-stress-32-10m-20260722140619/report.md
5. **OceanBase** — `sysbench-oceanbase-stress-32-10m-20260722135328` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-oceanbase-stress-32-10m-20260722135328/report.md
