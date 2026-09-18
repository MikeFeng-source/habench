# 跨库性能对比报告

- **生成时间**：2026-07-24 07:39:42 +0800
- **样本数**：7

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 TPS | 平均 TPS | 峰值 tpmC | 平均 tpmC | 平均 SQL ops/s | 峰值 SQL ops/s | SELECT/INSERT/UPDATE/DELETE avg | 延迟 Max avg/peak ms | 语句条数 | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| PostgreSQL | PostgreSQL | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:5432 | 8.3 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 3091.3 | 2635.7 | — | — | 2575.1 | 3549.2 | 899.2/664.7/674.0/337.3 | 165.3/4212.5 | 9 | 峰值 TPS 3091.3 · 平均 TPS 2635.7 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-postgresql-stress-32-1h-20260722191509/report.html) |
| MySQL | MySQL | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:3306 | 17.5 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1513.5 | 1343.3 | — | — | 1309.2 | 1735.7 | 459.5/334.0/343.7/172.0 | 98.7/1059.3 | 9 | 峰值 TPS 1513.5 · 平均 TPS 1343.3 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-mysql-stress-32-1h-20260722201408/report.html) |
| TiDB | TiDB | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 | 11.1 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1416.5 | 1272.0 | — | — | 1244.4 | 1623.0 | 436.9/317.3/326.7/163.6 | 92.8/1097.5 | 9 | 峰值 TPS 1416.5 · 平均 TPS 1272.0 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-tidb-stress-32-1h-20260722211308/report.html) |
| KaiwuDB | KaiwuDB | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | 31.7 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 2760.0 | 2399.5 | — | — | 2365.1 | 3174.6 | 826.2/610.3/618.8/309.9 | 157.2/2875.7 | 9 | 峰值 TPS 2760.0 · 平均 TPS 2399.5 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-kaiwudb-stress-32-1h-20260722221200/report.html) |
| OceanBase | OceanBase | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 | 30.6 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1428.6 | 1275.0 | — | — | 1245.1 | 1647.9 | 437.1/317.4/326.9/163.7 | 94.2/1338.5 | 9 | 峰值 TPS 1428.6 · 平均 TPS 1275.0 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-oceanbase-stress-32-1h-20260722231113/report.html) |
| CockroachDB | CockroachDB | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:26367, 10.110.105.76:26368, 10.110.105.77:26369 | 29.6 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 2847.9 | 2491.2 | — | — | 2431.6 | 3282.5 | 849.4/627.2/636.5/318.5 | 168.1/4330.0 | 9 | 峰值 TPS 2847.9 · 平均 TPS 2491.2 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-cockroachdb-stress-32-1h-20260723001025/report.html) |
| Yugabyte | YugabyteDB | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:5433, 10.110.105.76:5433, 10.110.105.77:5433 | 37.7 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1486.3 | 793.7 | — | — | 769.8 | 1640.6 | 271.5/193.9/202.7/101.7 | 260.8/2280.7 | 9 | 峰值 TPS 1486.3 · 平均 TPS 793.7 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-yugabyte-stress-32-1h-20260723010936/report.html) |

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
| SELECT | 461774 | 0 | 12.1 | 2.9 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 1386370 | 0 | 11.9 | 2.9 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 461738 | 0 | 9.9 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 460934 | 0 | 9.9 | 0.2 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 2731668 | 0 | 9.8 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| DELETE | 1386133 | 0 | 9.7 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| UPDATE | 1385315 | 0 | 9.7 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| SELECT | 925333 | 0 | 9.7 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |
| UPDATE | 1384544 | 0 | 9.7 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### MySQL（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 235631 | 0 | 12.0 | 5.7 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 705727 | 0 | 11.9 | 5.6 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 1369175 | 0 | 10.2 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| SELECT | 234915 | 0 | 9.7 | 0.4 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| DELETE | 705419 | 0 | 9.6 | 0.1 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 235086 | 0 | 9.6 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 704081 | 0 | 9.6 | 0.1 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| UPDATE | 704984 | 0 | 9.6 | 0.1 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 472116 | 0 | 9.5 | 0.1 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### TiDB（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 223304 | 0 | 13.8 | 6.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 669114 | 0 | 13.5 | 5.9 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 222855 | 0 | 11.4 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 222769 | 0 | 11.3 | 0.5 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 1295950 | 0 | 11.2 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| UPDATE | 667116 | 0 | 10.6 | 0.1 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| UPDATE | 668420 | 0 | 10.6 | 0.1 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| DELETE | 669039 | 0 | 10.5 | 0.1 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 447707 | 0 | 10.1 | 0.1 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### KaiwuDB（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 420156 | 0 | 13.1 | 3.2 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 1261409 | 0 | 12.8 | 3.2 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 2481850 | 0 | 11.3 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| SELECT | 420388 | 0 | 10.9 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 1259993 | 0 | 10.8 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| UPDATE | 1259609 | 0 | 10.8 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 419417 | 0 | 10.5 | 0.2 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| DELETE | 1261281 | 0 | 10.3 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 842243 | 0 | 10.2 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### OceanBase（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 224351 | 0 | 13.7 | 6.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 672176 | 0 | 13.6 | 5.9 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 223727 | 0 | 11.3 | 0.5 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 223920 | 0 | 11.2 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| DELETE | 671801 | 0 | 11.1 | 0.1 | `DELETE FROM sbtest? WHERE id = ?` |
| UPDATE | 670140 | 0 | 11.1 | 0.1 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| UPDATE | 671145 | 0 | 11.1 | 0.1 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 449650 | 0 | 11.0 | 0.1 | `SELECT c FROM sbtest? WHERE id = ?` |
| INSERT | 1301747 | 0 | 10.6 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### CockroachDB（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 436115 | 0 | 12.7 | 3.1 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 1309409 | 0 | 12.5 | 3.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 2577649 | 0 | 10.9 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| SELECT | 436293 | 0 | 10.4 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 435291 | 0 | 10.4 | 0.2 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 1307916 | 0 | 10.2 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| DELETE | 1308989 | 0 | 10.1 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| UPDATE | 1307505 | 0 | 10.1 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 874443 | 0 | 9.9 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### Yugabyte（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 139716 | 0 | 103.9 | 9.6 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 417762 | 0 | 103.8 | 9.5 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 139254 | 0 | 97.8 | 0.7 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 138611 | 0 | 95.4 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 794708 | 0 | 11.6 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| UPDATE | 416284 | 0 | 11.3 | 0.1 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| DELETE | 418035 | 0 | 11.0 | 0.1 | `DELETE FROM sbtest? WHERE id = ?` |
| UPDATE | 416608 | 0 | 11.0 | 0.1 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 280015 | 0 | 10.8 | 0.1 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

## 单库报告索引

1. **PostgreSQL** — `sysbench-postgresql-stress-32-1h-20260722191509` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-postgresql-stress-32-1h-20260722191509/report.md
2. **MySQL** — `sysbench-mysql-stress-32-1h-20260722201408` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-mysql-stress-32-1h-20260722201408/report.md
3. **TiDB** — `sysbench-tidb-stress-32-1h-20260722211308` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-tidb-stress-32-1h-20260722211308/report.md
4. **KaiwuDB** — `sysbench-kaiwudb-stress-32-1h-20260722221200` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-kaiwudb-stress-32-1h-20260722221200/report.md
5. **OceanBase** — `sysbench-oceanbase-stress-32-1h-20260722231113` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-oceanbase-stress-32-1h-20260722231113/report.md
6. **CockroachDB** — `sysbench-cockroachdb-stress-32-1h-20260723001025` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-cockroachdb-stress-32-1h-20260723001025/report.md
7. **Yugabyte** — `sysbench-yugabyte-stress-32-1h-20260723010936` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-yugabyte-stress-32-1h-20260723010936/report.md
