# 跨库性能对比报告

- **生成时间**：2026-07-24 00:55:31 +0800
- **样本数**：7

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 TPS | 平均 TPS | 峰值 tpmC | 平均 tpmC | 平均 SQL ops/s | 峰值 SQL ops/s | SELECT/INSERT/UPDATE/DELETE avg | 延迟 Max avg/peak ms | 语句条数 | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| PostgreSQL | PostgreSQL | sysbench | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:5432 | 8.8 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 5254.6 | 4356.2 | 0.0 | 0.0 | 4278.6 | 6083.2 | 1491.5/1109.1/1118.6/559.4 | 530.7/12777.7 | 9 | 峰值 TPS 5254.6 · 平均 TPS 4356.2 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-postgresql-stress-64-1h-20260723180140/report.html) |
| MySQL | MySQL | sysbench | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:3306 | 18.0 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 5023.0 | 2086.3 | 0.0 | 0.0 | 2040.3 | 5815.2 | 713.4/525.1/534.3/267.5 | 297.6/5859.5 | 9 | 峰值 TPS 5023.0 · 平均 TPS 2086.3 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-mysql-stress-64-1h-20260723190041/report.html) |
| TiDB | TiDB | sysbench | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 | 12.1 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 2439.4 | 1987.7 | 0.0 | 0.0 | 1934.6 | 2794.9 | 676.6/497.6/506.8/253.6 | 257.6/4055.0 | 9 | 峰值 TPS 2439.4 · 平均 TPS 1987.7 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-tidb-stress-64-1h-20260723195941/report.html) |
| KaiwuDB | KaiwuDB | sysbench | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | 47.8 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 4727.6 | 3921.8 | 0.0 | 0.0 | 3821.5 | 5484.8 | 1332.5/990.0/999.1/499.9 | 630.4/19069.5 | 9 | 峰值 TPS 4727.6 · 平均 TPS 3921.8 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-kaiwudb-stress-64-1h-20260723205836/report.html) |
| OceanBase | OceanBase | sysbench | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 | 10.3 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 4674.7 | 2003.1 | 0.0 | 0.0 | 1956.7 | 5383.1 | 684.1/503.6/512.3/256.6 | 256.7/2748.0 | 9 | 峰值 TPS 4674.7 · 平均 TPS 2003.1 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-oceanbase-stress-64-1h-20260723215807/report.html) |
| CockroachDB | CockroachDB | sysbench | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:26367, 10.110.105.76:26368, 10.110.105.77:26369 | 29.4 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 4832.0 | 3939.7 | 0.0 | 0.0 | 3840.6 | 5567.5 | 1339.6/994.9/1004.0/502.1 | 539.8/17143.0 | 9 | 峰值 TPS 4832.0 · 平均 TPS 3939.7 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-cockroachdb-stress-64-1h-20260723225659/report.html) |
| Yugabyte | YugabyteDB | sysbench | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:5433, 10.110.105.76:5433, 10.110.105.77:5433 | 41.1 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 4771.8 | 1212.9 | 0.0 | 0.0 | 1183.5 | 5496.4 | 414.8/302.1/310.8/155.7 | 533.4/9309.0 | 9 | 峰值 TPS 4771.8 · 平均 TPS 1212.9 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-yugabyte-stress-64-1h-20260723235610/report.html) |

## 说明

- **峰值 / 平均 TPS**：压力报告取窗口 max/avg；稳态/HA 报告若无窗口则回退到 RTO 基线。
- **峰值 / 平均 tpmC**：TPC-C 的 New-Order/分钟（≡ NOPM）；无 TPC-C 数据时为 —。
- **SQL ops / 延迟**：来自单库 `driver_sql.json`（或报告内发压端 SQL 指标表）；mixed OLTP 时常 SQL ops > TPS。
- **语句条数**：来自单库 `statements.json`（发压端 JDBC 归一化语句）；无 sidecar 时为 0。
- **初始化**：PREPARING 时长与灌数规模（来自单库报告）。

## TPS 叠加图（相对时间对齐）

![TPS overlay](./tps_overlay.png)

## 语句统计（各库 Top by 平均延迟）

### PostgreSQL（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 767576 | 0 | 15.0 | 1.8 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 2301870 | 0 | 14.8 | 1.7 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 766875 | 0 | 11.9 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 766053 | 0 | 11.9 | 0.1 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 4563869 | 1 | 11.8 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| DELETE | 2302240 | 0 | 11.7 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| UPDATE | 2301729 | 0 | 11.7 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| SELECT | 1535767 | 0 | 11.6 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |
| UPDATE | 2300811 | 0 | 11.6 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### MySQL（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 364522 | 0 | 16.4 | 3.7 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 1091802 | 0 | 16.3 | 3.6 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 2143999 | 0 | 13.1 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| SELECT | 363585 | 0 | 12.9 | 0.3 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 363716 | 0 | 12.6 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 1091200 | 0 | 12.5 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| UPDATE | 1090974 | 0 | 12.5 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| DELETE | 1092082 | 0 | 12.4 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 729428 | 0 | 12.4 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### TiDB（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 349822 | 0 | 18.3 | 3.9 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 1047728 | 0 | 18.2 | 3.8 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 348938 | 0 | 14.5 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 348897 | 0 | 14.5 | 0.3 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 2056017 | 0 | 14.0 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| UPDATE | 1046597 | 0 | 13.5 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| UPDATE | 1047093 | 0 | 13.4 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| DELETE | 1047880 | 0 | 13.3 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 699938 | 0 | 12.9 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### KaiwuDB（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 693868 | 0 | 16.4 | 2.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 2081159 | 0 | 15.8 | 1.9 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 4121903 | 0 | 13.6 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| DELETE | 2080800 | 7 | 13.4 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 692749 | 0 | 13.1 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 2080356 | 0 | 12.9 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| UPDATE | 2079366 | 0 | 12.9 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 692621 | 0 | 12.6 | 0.2 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 1388250 | 0 | 12.2 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### OceanBase（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 349368 | 0 | 18.5 | 3.8 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 1045613 | 0 | 18.2 | 3.8 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 348180 | 0 | 14.4 | 0.3 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 348376 | 0 | 14.1 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 1045534 | 0 | 14.1 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| DELETE | 1045976 | 0 | 14.0 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 698917 | 0 | 14.0 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |
| UPDATE | 1044785 | 0 | 14.0 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| INSERT | 2052161 | 0 | 13.4 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### CockroachDB（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 697292 | 0 | 16.5 | 1.9 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 2090630 | 2 | 16.3 | 1.9 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 4141344 | 0 | 13.5 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| SELECT | 695990 | 0 | 13.1 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 695825 | 0 | 13.0 | 0.2 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| DELETE | 2090240 | 0 | 12.7 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| UPDATE | 2089690 | 0 | 12.7 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| UPDATE | 2088826 | 0 | 12.7 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 1394662 | 0 | 12.5 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### Yugabyte（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 209301 | 0 | 144.1 | 6.4 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 625569 | 0 | 143.9 | 6.3 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 208317 | 0 | 132.5 | 0.5 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 208195 | 0 | 130.6 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 1213145 | 0 | 13.6 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| UPDATE | 625148 | 0 | 13.6 | 0.1 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| SELECT | 418147 | 0 | 13.6 | 0.1 | `SELECT c FROM sbtest? WHERE id = ?` |
| DELETE | 626655 | 0 | 13.5 | 0.1 | `DELETE FROM sbtest? WHERE id = ?` |
| UPDATE | 625155 | 0 | 13.4 | 0.1 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

## 单库报告索引

1. **PostgreSQL** — `sysbench-postgresql-stress-64-1h-20260723180140` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-postgresql-stress-64-1h-20260723180140/report.md
2. **MySQL** — `sysbench-mysql-stress-64-1h-20260723190041` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-mysql-stress-64-1h-20260723190041/report.md
3. **TiDB** — `sysbench-tidb-stress-64-1h-20260723195941` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-tidb-stress-64-1h-20260723195941/report.md
4. **KaiwuDB** — `sysbench-kaiwudb-stress-64-1h-20260723205836` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-kaiwudb-stress-64-1h-20260723205836/report.md
5. **OceanBase** — `sysbench-oceanbase-stress-64-1h-20260723215807` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-oceanbase-stress-64-1h-20260723215807/report.md
6. **CockroachDB** — `sysbench-cockroachdb-stress-64-1h-20260723225659` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-cockroachdb-stress-64-1h-20260723225659/report.md
7. **Yugabyte** — `sysbench-yugabyte-stress-64-1h-20260723235610` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-yugabyte-stress-64-1h-20260723235610/report.md
