# 跨库性能对比报告

- **生成时间**：2026-07-23 17:59:11 +0800
- **样本数**：7

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 TPS | 平均 TPS | 峰值 tpmC | 平均 tpmC | 平均 SQL ops/s | 峰值 SQL ops/s | SELECT/INSERT/UPDATE/DELETE avg | 延迟 Max avg/peak ms | 语句条数 | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| PostgreSQL | PostgreSQL | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:5432 | 8.3 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 3091.3 | 2628.1 | — | — | 2559.3 | 3549.2 | 893.8/660.3/669.9/335.2 | 174.4/4212.5 | 9 | 峰值 TPS 3091.3 · 平均 TPS 2628.1 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-postgresql-stress-32-1h-20260722191509/report.html) |
| MySQL | MySQL | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:3306 | 17.5 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 3037.5 | 1349.3 | — | — | 1317.4 | 3544.8 | 462.2/336.1/345.9/173.1 | 100.8/1331.7 | 9 | 峰值 TPS 3037.5 · 平均 TPS 1349.3 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-mysql-stress-32-1h-20260722201408/report.html) |
| TiDB | TiDB | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 | 11.1 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1484.4 | 1269.5 | — | — | 1239.0 | 1698.7 | 435.0/315.8/325.3/162.9 | 95.9/1097.5 | 9 | 峰值 TPS 1484.4 · 平均 TPS 1269.5 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-tidb-stress-32-1h-20260722211308/report.html) |
| KaiwuDB | KaiwuDB | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | 31.7 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 2760.0 | 2383.5 | — | — | 2342.5 | 3174.6 | 818.4/604.2/612.9/306.9 | 163.3/2875.7 | 9 | 峰值 TPS 2760.0 · 平均 TPS 2383.5 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-kaiwudb-stress-32-1h-20260722221200/report.html) |
| OceanBase | OceanBase | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 | 30.6 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 2393.7 | 1284.0 | — | — | 1251.1 | 2746.6 | 439.2/318.9/328.5/164.5 | 99.7/1622.0 | 9 | 峰值 TPS 2393.7 · 平均 TPS 1284.0 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-oceanbase-stress-32-1h-20260722231113/report.html) |
| CockroachDB | CockroachDB | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:26367, 10.110.105.76:26368, 10.110.105.77:26369 | 29.6 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 2847.9 | 2475.0 | — | — | 2408.6 | 3282.5 | 841.4/621.0/630.6/315.5 | 176.6/4330.0 | 9 | 峰值 TPS 2847.9 · 平均 TPS 2475.0 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-cockroachdb-stress-32-1h-20260723001025/report.html) |
| Yugabyte | YugabyteDB | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:5433, 10.110.105.76:5433, 10.110.105.77:5433 | 37.7 s | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 2802.3 | 807.8 | — | — | 783.1 | 3237.0 | 276.2/197.2/206.3/103.5 | 266.9/2795.0 | 9 | 峰值 TPS 2802.3 · 平均 TPS 807.8 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-yugabyte-stress-32-1h-20260723010936/report.html) |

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
