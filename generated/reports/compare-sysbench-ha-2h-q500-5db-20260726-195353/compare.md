# 跨库性能对比报告

- **生成时间**：2026-07-26 19:53:53 +0800
- **样本数**：5

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 TPS | 平均 TPS | 峰值 tpmC | 平均 tpmC | 平均 SQL ops/s | 峰值 SQL ops/s | SELECT/INSERT/UPDATE/DELETE avg | 延迟 Max avg/peak ms | 语句条数 | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| kaiwudb | KaiwuDB | sysbench | 稳态测试（限速）· steady | 32 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | 45.3 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 522.8 | 493.6 | — | — | 425.1 | 552.2 | 0.0/425.1/0.0/0.0 | 68.3/5615.5 | 1 | 通过 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-kaiwudb-ha-2h-q500-20260724190544/report.html) |
| tidb | TiDB | sysbench | 稳态测试（限速）· steady | 32 | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 | 31.5 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 565.8 | 482.5 | — | — | 414.4 | 579.9 | 0.0/414.4/0.0/0.0 | 146.3/5699.0 | 1 | 通过 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-tidb-ha-2h-q500-20260724210801/report.html) |
| oceanbase | OceanBase | sysbench | 稳态测试（限速）· steady | 32 | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 | 15.4 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 516.9 | 506.4 | — | — | 432.5 | 519.5 | 0.0/432.5/0.0/0.0 | 47.1/1363.3 | 1 | 通过 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-oceanbase-ha-2h-q500-20260724230920/report.html) |
| yugabyte | YugabyteDB | sysbench | 稳态测试（限速）· steady | 32 | 10.110.105.75:5433, 10.110.105.76:5433, 10.110.105.77:5433 | 44.1 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 516.0 | 505.2 | — | — | 430.2 | 518.2 | 0.0/430.2/0.0/0.0 | 44.7/2239.0 | 1 | 通过 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-yugabyte-ha-2h-q500-20260725014331/report.html) |
| cockroachdb | CockroachDB | sysbench | 稳态测试（限速）· steady | 32 | 10.110.105.75:26367, 10.110.105.76:26368, 10.110.105.77:26369 | 37.7 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 516.3 | 504.1 | — | — | 432.8 | 516.0 | 0.0/432.8/0.0/0.0 | 38.0/722.3 | 1 | 通过 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-cockroachdb-ha-2h-q500-20260726143242/report.html) |

## 说明

- **峰值 / 平均 TPS**：压力报告取窗口 max/avg；稳态/HA 报告若无窗口则回退到 RTO 基线。
- **峰值 / 平均 tpmC**：TPC-C 的 New-Order/分钟（≡ NOPM）；无 TPC-C 数据时为 —。
- **SQL ops / 延迟**：来自单库 `driver_sql.json`（或报告内发压端 SQL 指标表）；mixed OLTP 时常 SQL ops > TPS。
- **语句条数**：来自单库 `statements.json`（发压端 JDBC 归一化语句）；无 sidecar 时为 0。
- **初始化**：PREPARING 时长与灌数规模（来自单库报告）。

## TPS 叠加图（相对时间对齐）

![TPS overlay](./tps_overlay.png)

## 语句统计（各库 Top by 平均延迟）

### kaiwudb（共 1 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| INSERT | 3558170 | 70 | 30.6 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |

共 1 条归一化语句；上表展示延迟最高的 1 条。

### tidb（共 1 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| INSERT | 3478666 | 21 | 44.8 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |

共 1 条归一化语句；上表展示延迟最高的 1 条。

### oceanbase（共 1 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| INSERT | 3659362 | 22 | 27.8 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |

共 1 条归一化语句；上表展示延迟最高的 1 条。

### yugabyte（共 1 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| INSERT | 3651485 | 27 | 26.4 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |

共 1 条归一化语句；上表展示延迟最高的 1 条。

### cockroachdb（共 1 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| INSERT | 3639246 | 85 | 28.2 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |

共 1 条归一化语句；上表展示延迟最高的 1 条。

## 单库报告索引

1. **kaiwudb** — `sysbench-kaiwudb-ha-2h-q500-20260724190544` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-kaiwudb-ha-2h-q500-20260724190544/report.md
2. **tidb** — `sysbench-tidb-ha-2h-q500-20260724210801` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-tidb-ha-2h-q500-20260724210801/report.md
3. **oceanbase** — `sysbench-oceanbase-ha-2h-q500-20260724230920` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-oceanbase-ha-2h-q500-20260724230920/report.md
4. **yugabyte** — `sysbench-yugabyte-ha-2h-q500-20260725014331` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-yugabyte-ha-2h-q500-20260725014331/report.md
5. **cockroachdb** — `sysbench-cockroachdb-ha-2h-q500-20260726143242` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-cockroachdb-ha-2h-q500-20260726143242/report.md
