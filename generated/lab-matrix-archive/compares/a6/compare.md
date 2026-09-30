# 跨库性能对比报告

- **生成时间**：2026-09-29 15:10:55 +0800
- **样本数**：7
- **测试时间（样本）**：2026-09-24 16:25:04 +0800 ~ 2026-09-26 18:05:38 +0800

## 测试场景说明

本对照汇总 **同场景多库** 实验结果，用于横向对比吞吐/失败率（或 HA 指标）。各库「测试时间」可能略有先后（串行跑库），以表内时刻为准。

| 项 | 值 |
| --- | --- |
| 对照样本数 | 7 |
| 场景标签（去重） | Sysbench OLTP（mixed OLTP） · 压力 |
| 测试类型（去重） | 压力测试（不限速，测极限吞吐） |
| 测试时间（样本） | 2026-09-24 16:25:04 +0800 ~ 2026-09-26 18:05:38 +0800 |
| 主要看什么 | 仅成功 TPS / tpmC（若有）+ 失败数/失败率；HA 批次另看 RTO/RPO/校验 |

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 测试时间 | 压测场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 TPS（仅成功） | 平均 TPS（仅成功） | 平均 tpmC（仅成功） | Overall tpmC | 失败数（驱动） | 失败率（驱动） | 平均 SQL ops/s | 峰值 SQL ops/s | SELECT/INSERT/UPDATE/DELETE avg | 语句延迟 Max avg/peak ms | 语句条数 | RTO | RPO(行) | 校验 | 故障类型 | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| PostgreSQL | PostgreSQL | 2026-09-24 16:25:04 +0800 | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:5432 | — | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 48914.7 | 24637.1 | — | — | — | — | — | — | —/—/—/— | —/— | 9 | — | 0 | PASS | — | 通过（峰值 TPS 48914.7，平均 TPS 24637.1） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-postgresql-stress-64-8h-20260924162004/report.html) |
| MySQL | MySQL | 2026-09-25 00:41:21 +0800 | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:3306 | — | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 53190.3 | 26533.4 | — | — | — | — | — | — | —/—/—/— | —/— | 9 | — | 0 | PASS | — | 通过（峰值 TPS 53190.3，平均 TPS 26533.4） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-mysql-stress-64-8h-20260925003621/report.html) |
| TiDB | TiDB | 2026-09-25 08:57:51 +0800 | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 | — | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 22691.6 | 22691.6 | — | — | — | — | — | — | —/—/—/— | —/— | 9 | — | 0 | PASS | — | 通过（峰值 TPS 22691.6，平均 TPS 22691.6） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-tidb-stress-64-8h-20260925085251/report.html) |
| KaiwuDB | KaiwuDB | 2026-09-25 17:14:37 +0800 | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | — | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 6533.9 | 6533.9 | — | — | — | — | — | — | —/—/—/— | —/— | 9 | — | 0 | PASS | — | 通过（峰值 TPS 6533.9，平均 TPS 6533.9） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-kaiwudb-stress-64-8h-20260925170937/report.html) |
| OceanBase | OceanBase | 2026-09-26 01:31:47 +0800 | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 | — | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 10663.2 | 10663.2 | — | — | — | — | — | — | —/—/—/— | —/— | 9 | — | 0 | PASS | — | 通过（峰值 TPS 10663.2，平均 TPS 10663.2） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-oceanbase-stress-64-8h-20260926012647/report.html) |
| CockroachDB | CockroachDB | 2026-09-26 09:48:03 +0800 | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:26367, 10.110.105.76:26368, 10.110.105.77:26369 | — | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 200771.7 | 198374.0 | — | — | — | — | — | — | —/—/—/— | —/— | 9 | — | 0 | PASS | — | 通过（峰值 TPS 200771.7，平均 TPS 198374.0） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-cockroachdb-stress-64-8h-20260926094303/report.html) |
| Yugabyte | YugabyteDB | 2026-09-26 18:05:38 +0800 | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:5433, 10.110.105.76:5433, 10.110.105.77:5433 | — | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 189.5 | 189.5 | — | — | — | — | — | — | —/—/—/— | —/— | 9 | — | 0 | PASS | — | 通过（峰值 TPS 189.5，平均 TPS 189.5） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-yugabyte-stress-64-8h-20260926180038/report.html) |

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
| — | 216056222 | 0 | — | 0.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 36010813 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 36007899 | 0 | — | 0.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 108041128 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 36011527 | 0 | — | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 108034071 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 108036000 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 72029565 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |
| — | 108031020 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### MySQL（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 232360723 | 0 | — | 0.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 38729333 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 116188320 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 38723233 | 0 | — | 0.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 116180951 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 77464347 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |
| — | 116190178 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 116185505 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| — | 38725771 | 0 | — | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### TiDB（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 199050700 | 0 | — | 0.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 33177303 | 0 | — | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 33179912 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 33173103 | 0 | — | 0.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 99535005 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 99536200 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 99523295 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 99528858 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| — | 66358876 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### KaiwuDB（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 57218521 | 0 | — | 0.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 9543068 | 0 | — | 0.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 9543223 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 28627908 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 28612279 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| — | 9542136 | 0 | — | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 28619548 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 28626702 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 19086437 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### OceanBase（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 93385093 | 0 | — | 0.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 15563818 | 0 | — | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 15572234 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 15564657 | 0 | — | 0.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 46708174 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 31139472 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |
| — | 46699055 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 46696486 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| — | 46707260 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### CockroachDB（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 30647606 | 0 | — | 0.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 9681597 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 9670755 | 0 | — | 0.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 9680721 | 0 | — | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 29050543 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 29065671 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 29084126 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| — | 29075549 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 19375480 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### Yugabyte（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 827456 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 276353 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 275162 | 0 | — | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 275061 | 0 | — | 0.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 1615710 | 0 | — | 0.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 826478 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 828213 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 826847 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| — | 552826 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

## 单库报告索引

1. **PostgreSQL** — `sysbench-postgresql-stress-64-8h-20260924162004` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-postgresql-stress-64-8h-20260924162004/report.md
2. **MySQL** — `sysbench-mysql-stress-64-8h-20260925003621` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-mysql-stress-64-8h-20260925003621/report.md
3. **TiDB** — `sysbench-tidb-stress-64-8h-20260925085251` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-tidb-stress-64-8h-20260925085251/report.md
4. **KaiwuDB** — `sysbench-kaiwudb-stress-64-8h-20260925170937` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-kaiwudb-stress-64-8h-20260925170937/report.md
5. **OceanBase** — `sysbench-oceanbase-stress-64-8h-20260926012647` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-oceanbase-stress-64-8h-20260926012647/report.md
6. **CockroachDB** — `sysbench-cockroachdb-stress-64-8h-20260926094303` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-cockroachdb-stress-64-8h-20260926094303/report.md
7. **Yugabyte** — `sysbench-yugabyte-stress-64-8h-20260926180038` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/sysbench-yugabyte-stress-64-8h-20260926180038/report.md
