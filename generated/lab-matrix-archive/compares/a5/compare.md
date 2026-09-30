# 跨库性能对比报告

- **生成时间**：2026-09-29 15:10:54 +0800
- **样本数**：7
- **测试时间（样本）**：2026-09-24 07:43:38 +0800 ~ 2026-09-24 15:07:31 +0800

## 测试场景说明

本对照汇总 **同场景多库** 实验结果，用于横向对比吞吐/失败率（或 HA 指标）。各库「测试时间」可能略有先后（串行跑库），以表内时刻为准。

| 项 | 值 |
| --- | --- |
| 对照样本数 | 7 |
| 场景标签（去重） | Sysbench OLTP（mixed OLTP） · 压力 |
| 测试类型（去重） | 压力测试（不限速，测极限吞吐） |
| 测试时间（样本） | 2026-09-24 07:43:38 +0800 ~ 2026-09-24 15:07:31 +0800 |
| 主要看什么 | 仅成功 TPS / tpmC（若有）+ 失败数/失败率；HA 批次另看 RTO/RPO/校验 |

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 测试时间 | 压测场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 TPS（仅成功） | 平均 TPS（仅成功） | 平均 tpmC（仅成功） | Overall tpmC | 失败数（驱动） | 失败率（驱动） | 平均 SQL ops/s | 峰值 SQL ops/s | SELECT/INSERT/UPDATE/DELETE avg | 语句延迟 Max avg/peak ms | 语句条数 | RTO | RPO(行) | 校验 | 故障类型 | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| PostgreSQL | PostgreSQL | 2026-09-24 07:43:38 +0800 | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:5432 | — | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 48205.2 | 35095.0 | — | — | — | — | — | — | —/—/—/— | —/— | 9 | — | 0 | PASS | — | 通过（峰值 TPS 48205.2，平均 TPS 35095.0） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-postgresql-stress-64-1h-20260924074138/report.html) |
| MySQL | MySQL | 2026-09-24 08:57:03 +0800 | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:3306 | — | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 77620.9 | 51495.2 | — | — | — | — | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（峰值 TPS 77620.9，平均 TPS 51495.2） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-mysql-stress-64-1h-20260924085503/report.html) |
| TiDB | TiDB | 2026-09-24 10:11:15 +0800 | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 | — | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 24630.1 | 22855.4 | — | — | — | — | — | — | —/—/—/— | —/— | 9 | — | 0 | PASS | — | 通过（峰值 TPS 24630.1，平均 TPS 22855.4） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-tidb-stress-64-1h-20260924100915/report.html) |
| KaiwuDB | KaiwuDB | 2026-09-24 11:24:51 +0800 | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | — | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 7820.9 | 5851.1 | — | — | — | — | — | — | —/—/—/— | —/— | 9 | — | 0 | PASS | — | 通过（峰值 TPS 7820.9，平均 TPS 5851.1） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-kaiwudb-stress-64-1h-20260924112251/report.html) |
| OceanBase | OceanBase | 2026-09-24 12:38:53 +0800 | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 | — | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 11123.9 | 10687.4 | — | — | — | — | — | — | —/—/—/— | —/— | 9 | — | 0 | PASS | — | 通过（峰值 TPS 11123.9，平均 TPS 10687.4） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-oceanbase-stress-64-1h-20260924123653/report.html) |
| CockroachDB | CockroachDB | 2026-09-24 13:52:11 +0800 | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:26367, 10.110.105.76:26368, 10.110.105.77:26369 | — | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 43763.7 | 41417.7 | — | — | — | — | — | — | —/—/—/— | —/— | 9 | — | 0 | PASS | — | 通过（峰值 TPS 43763.7，平均 TPS 41417.7） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-cockroachdb-stress-64-1h-20260924135011/report.html) |
| Yugabyte | YugabyteDB | 2026-09-24 15:07:31 +0800 | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:5433, 10.110.105.76:5433, 10.110.105.77:5433 | — | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1381.0 | 502.7 | — | — | — | — | — | — | —/—/—/— | —/— | 9 | — | 0 | PASS | — | 通过（峰值 TPS 1381.0，平均 TPS 502.7） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-yugabyte-stress-64-1h-20260924150531/report.html) |

## 说明

- **测试时间**：各库实验实际开始时刻（timeline / run_id），用于区分同场景不同批次；不是报告生成时间。
- **峰值 / 平均 TPS**：压力报告取窗口 max/avg；稳态/HA 报告若无窗口则回退到 RTO 基线。
- **峰值 / 平均 tpmC**：TPC-C 的 New-Order/分钟（≡ NOPM）；无 TPC-C 数据时为 —。
- **SQL ops / 延迟**：来自单库 `driver_sql.json`（或报告内发压端 SQL 指标表）；mixed OLTP 时常 SQL ops > TPS。
- **语句条数**：来自单库 `statements.json`（发压端 JDBC 归一化语句）；无 sidecar 时为 0。
- **初始化**：PREPARING 墙钟时长。若标注「跳过灌数」表示库中已有 schema，本次未重新灌数（短耗时是检查开销，不是装数时间）。「含建表/灌数」才是真实装数。

## 主机资源使用对比（压测窗口）

| 库 / 标签 | 采集主机数 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- | --- |
| PostgreSQL | 0 | — / — | — / — | — | — |
| MySQL | 0 | — / — | — / — | — | — |
| TiDB | 0 | — / — | — / — | — | — |
| KaiwuDB | 0 | — / — | — / — | — | — |
| OceanBase | 0 | — / — | — / — | — | — |
| CockroachDB | 0 | — / — | — / — | — | — |
| Yugabyte | 0 | — / — | — / — | — | — |

CPU/内存/磁盘 IO 来自各单库 `host_metrics/*/metrics.csv`（跨主机样本合并后的 avg/max）。

## 数据目录占用对比

| 库 / 标签 | 初始目录 | 结束目录 | 目录增长 | 写入 IO（累计） | 压缩比 |
| --- | --- | --- | --- | --- | --- |
| PostgreSQL | — | — | — | — | — |
| MySQL | — | — | — | — | — |
| TiDB | — | — | — | — | — |
| KaiwuDB | — | — | — | — | — |
| OceanBase | — | — | — | — | — |
| CockroachDB | — | — | — | — | — |
| Yugabyte | — | — | — | — | — |

目录占用来自 `datadir_size.json`；mixed OLTP 不计算压缩比。写入 IO 为压测窗口磁盘写字节累计（有主机指标时）。

### OceanBase clog 说明

`clog` 是 redo/提交日志（类似 WAL），部署时 **预分配** 可达数百 GB/节点，不是业务数据。本批 ※ 为整树 `du`（含 clog），体积虚高；正式对比只看 `data/sstable` + `data/slog`。

## 语句统计（各库 Top by 平均延迟）

### PostgreSQL（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 39886080 | 0 | — | 0.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 6651398 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 6653185 | 0 | — | 0.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 19952464 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 6655164 | 0 | — | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 19961428 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 19954372 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 13307752 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |
| — | 19957999 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### MySQL（共 0 条）

无语句快照。

### TiDB（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 26214407 | 0 | — | 0.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 4374104 | 0 | — | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 4376386 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 4375837 | 0 | — | 0.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 13120992 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 13126582 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 13126338 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 13122657 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| — | 8752613 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### KaiwuDB（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 6649100 | 0 | — | 0.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 1113619 | 0 | — | 0.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 1115435 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 3343382 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| — | 3344624 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 1113126 | 0 | — | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 3342408 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 3344119 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 2231506 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### OceanBase（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 12170727 | 0 | — | 0.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 2032667 | 0 | — | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 2037259 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 2035483 | 0 | — | 0.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 6103526 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 6106130 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 6104542 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 4071630 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |
| — | 6100944 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### CockroachDB（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 48067982 | 0 | — | 0.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 8016515 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 8016395 | 0 | — | 0.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 8018158 | 0 | — | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 24046769 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 24048798 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 24042651 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| — | 24050804 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 16033319 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### Yugabyte（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 279282 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 93224 | 0 | — | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 93478 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 92869 | 0 | — | 0.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 519954 | 0 | — | 0.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 279170 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 280218 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 279120 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| — | 186571 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

## 单库报告索引

1. **PostgreSQL** — `sysbench-postgresql-stress-64-1h-20260924074138` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-postgresql-stress-64-1h-20260924074138/report.md
2. **MySQL** — `sysbench-mysql-stress-64-1h-20260924085503` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-mysql-stress-64-1h-20260924085503/report.md
3. **TiDB** — `sysbench-tidb-stress-64-1h-20260924100915` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-tidb-stress-64-1h-20260924100915/report.md
4. **KaiwuDB** — `sysbench-kaiwudb-stress-64-1h-20260924112251` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-kaiwudb-stress-64-1h-20260924112251/report.md
5. **OceanBase** — `sysbench-oceanbase-stress-64-1h-20260924123653` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-oceanbase-stress-64-1h-20260924123653/report.md
6. **CockroachDB** — `sysbench-cockroachdb-stress-64-1h-20260924135011` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-cockroachdb-stress-64-1h-20260924135011/report.md
7. **Yugabyte** — `sysbench-yugabyte-stress-64-1h-20260924150531` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-yugabyte-stress-64-1h-20260924150531/report.md
