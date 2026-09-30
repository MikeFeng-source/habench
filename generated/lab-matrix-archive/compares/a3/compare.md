# 跨库性能对比报告

- **生成时间**：2026-09-29 15:10:53 +0800
- **样本数**：6
- **测试时间（样本）**：2026-09-22 00:34:04 +0800 ~ 2026-09-23 08:14:53 +0800

## 测试场景说明

本对照汇总 **同场景多库** 实验结果，用于横向对比吞吐/失败率（或 HA 指标）。各库「测试时间」可能略有先后（串行跑库），以表内时刻为准。

| 项 | 值 |
| --- | --- |
| 对照样本数 | 6 |
| 场景标签（去重） | TPC-C · 压力 · wh=100；TPC-C · 压力 · wh=50 |
| 测试类型（去重） | 压力测试（不限速，测极限吞吐） |
| 测试时间（样本） | 2026-09-22 00:34:04 +0800 ~ 2026-09-23 08:14:53 +0800 |
| 主要看什么 | 仅成功 TPS / tpmC（若有）+ 失败数/失败率；HA 批次另看 RTO/RPO/校验 |

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 测试时间 | 压测场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 TPS（仅成功） | 平均 TPS（仅成功） | 平均 tpmC（仅成功） | Overall tpmC | 失败数（驱动） | 失败率（驱动） | 平均 SQL ops/s | 峰值 SQL ops/s | SELECT/INSERT/UPDATE/DELETE avg | 语句延迟 Max avg/peak ms | 语句条数 | RTO | RPO(行) | 校验 | 故障类型 | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| PostgreSQL-wh50 | PostgreSQL | 2026-09-22 00:34:04 +0800 | TPC-C · 压力 · wh=50 | 压力测试（不限速，测极限吞吐） | sutThreads=80 | 10.110.105.75:5432 | — | 50 仓（TPC-C warehouses） | 1753.7 | 1552.3 | — | — | 0 | 0.00% | — | — | —/—/—/— | —/— | 15 | — | 0 | PASS | — | 通过（峰值 TPS 1753.7，平均 TPS 1552.3） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tpcc-postgresql-wh50-stress-1h-20260922003204/report.html) |
| MySQL-wh50 | MySQL | 2026-09-22 01:52:05 +0800 | TPC-C · 压力 · wh=50 | 压力测试（不限速，测极限吞吐） | sutThreads=80 | 10.110.105.75:3306 | — | 50 仓（TPC-C warehouses） | 1195.8 | 1064.9 | — | — | — | — | — | — | —/—/—/— | —/— | 15 | — | 0 | PASS | — | 通过（峰值 TPS 1195.8，平均 TPS 1064.9） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tpcc-mysql-wh50-stress-1h-20260922015005/report.html) |
| TiDB-wh50 | TiDB | 2026-09-22 06:11:36 +0800 | TPC-C · 压力 · wh=50 | 压力测试（不限速，测极限吞吐） | sutThreads=80 | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 | — | 50 仓（TPC-C warehouses） | 1719.5 | 1527.6 | — | — | 0 | 0.00% | — | — | —/—/—/— | —/— | 15 | — | 0 | PASS | — | 通过（峰值 TPS 1719.5，平均 TPS 1527.6） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tpcc-tidb-wh50-stress-1h-20260922060936/report.html) |
| PostgreSQL-wh100 | PostgreSQL | 2026-09-23 02:15:53 +0800 | TPC-C · 压力 · wh=100 | 压力测试（不限速，测极限吞吐） | sutThreads=80 | 10.110.105.75:5432 | — | 100 仓（TPC-C warehouses） | 1520.0 | 1326.9 | — | — | — | — | — | — | —/—/—/— | —/— | 15 | — | 0 | PASS | — | 通过（峰值 TPS 1520.0，平均 TPS 1326.9） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tpcc-postgresql-wh100-stress-1h-20260923021353/report.html) |
| MySQL-wh100 | MySQL | 2026-09-23 06:59:32 +0800 | TPC-C · 压力 · wh=100 | 压力测试（不限速，测极限吞吐） | sutThreads=80 | 10.110.105.75:3306 | — | 100 仓（TPC-C warehouses） | 980.5 | 854.7 | — | — | — | — | — | — | —/—/—/— | —/— | 15 | — | 0 | PASS | — | 通过（峰值 TPS 980.5，平均 TPS 854.7） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tpcc-mysql-wh100-stress-1h-20260923065732/report.html) |
| TiDB-wh100 | TiDB | 2026-09-23 08:14:53 +0800 | TPC-C · 压力 · wh=100 | 压力测试（不限速，测极限吞吐） | sutThreads=80 | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 | — | 100 仓（TPC-C warehouses） | 1677.5 | 1534.9 | — | — | — | — | — | — | —/—/—/— | —/— | 15 | — | 0 | PASS | — | 通过（峰值 TPS 1677.5，平均 TPS 1534.9） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tpcc-tidb-wh100-stress-1h-20260923081253/report.html) |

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
| PostgreSQL-wh50 | 0 | — / — | — / — | — | — |
| MySQL-wh50 | 0 | — / — | — / — | — | — |
| TiDB-wh50 | 0 | — / — | — / — | — | — |
| PostgreSQL-wh100 | 0 | — / — | — / — | — | — |
| MySQL-wh100 | 0 | — / — | — / — | — | — |
| TiDB-wh100 | 0 | — / — | — / — | — | — |

CPU/内存/磁盘 IO 来自各单库 `host_metrics/*/metrics.csv`（跨主机样本合并后的 avg/max）。

## 数据目录占用对比

| 库 / 标签 | 初始目录 | 结束目录 | 目录增长 | 写入 IO（累计） | 压缩比 |
| --- | --- | --- | --- | --- | --- |
| PostgreSQL-wh50 | — | — | — | — | — |
| MySQL-wh50 | — | — | — | — | — |
| TiDB-wh50 | — | — | — | — | — |
| PostgreSQL-wh100 | — | — | — | — | — |
| MySQL-wh100 | — | — | — | — | — |
| TiDB-wh100 | — | — | — | — | — |

目录占用来自 `datadir_size.json`；mixed OLTP 不计算压缩比。写入 IO 为压测窗口磁盘写字节累计（有主机指标时）。

## 语句统计（各库 Top by 平均延迟）

### PostgreSQL-wh50（共 15 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 227334 | 0 | — | 0.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id DESC LIMIT 1` |
| — | 227744 | 0 | — | 0.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity < ? AND s_i_id IN (SELECT ol_i_id FROM ...` |
| — | 545513 | 0 | — | 0.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| — | 2338598 | 0 | — | 0.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| — | 2338602 | 0 | — | 0.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| — | 2390714 | 0 | — | 0.0 | `SELECT d_tax, d_next_o_id FROM bmsql_district WHERE d_w_id = ? AND d_id = ? FOR UPDATE` |
| — | 2390713 | 0 | — | 0.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_dist_info) VALUES (?, ?, ?, ?, ?, ?, ...` |
| — | 2390713 | 0 | — | 0.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt + ? WHERE s_w_id = ? AND s_i_id = ?` |
| — | 1538737 | 0 | — | 0.0 | `SELECT c_id FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_last = ? ORDER BY c_first` |
| — | 2390714 | 0 | — | 0.0 | `INSERT INTO bmsql_oorder (o_id, o_d_id, o_w_id, o_c_id, o_entry_d, o_ol_cnt, o_all_local) VALUES (?, ?, ?, ?, ?, ?, ?)` |
| — | 2338598 | 0 | — | 0.0 | `SELECT c_first, c_middle, c_last, c_street_1, c_street_2, c_city, c_state, c_zip, c_phone, c_since, c_credit, c_credit_lim, c_discount, c_balance FROM bmsql_...` |
| — | 2390714 | 0 | — | 0.0 | `SELECT c_discount, c_last, c_credit, w_tax FROM bmsql_customer JOIN bmsql_warehouse ON (w_id = c_w_id) WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 2390714 | 0 | — | 0.0 | `INSERT INTO bmsql_new_order (no_o_id, no_d_id, no_w_id) VALUES (?, ?, ?)` |
| — | 227337 | 0 | — | 0.0 | `SELECT c_first, c_middle, c_last, c_balance FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 227334 | 0 | — | 0.0 | `SELECT ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ? ORDER BY ol_number` |

共 15 条归一化语句；上表展示延迟最高的 15 条。

### MySQL-wh50（共 15 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 156036 | 0 | — | 0.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity < ? AND s_i_id IN (SELECT ol_i_id FROM ...` |
| — | 154724 | 0 | — | 0.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id DESC LIMIT 1` |
| — | 1050867 | 0 | — | 0.0 | `SELECT c_id FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_last = ? ORDER BY c_first` |
| — | 287821 | 0 | — | 0.0 | `UPDATE bmsql_oorder SET o_carrier_id = ? WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| — | 287821 | 0 | — | 0.0 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 287820 | 0 | — | 0.0 | `UPDATE bmsql_customer SET c_balance = c_balance + ?, c_delivery_cnt = c_delivery_cnt + 1 WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 157795 | 0 | — | 0.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt + 1, c_data = ? WHERE c_w_id = ? AND c_...` |
| — | 1439404 | 0 | — | 0.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt + 1 WHERE c_w_id = ? AND c_d_id = ? AND...` |
| — | 287821 | 0 | — | 0.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| — | 1597209 | 0 | — | 0.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| — | 1597193 | 0 | — | 0.0 | `INSERT INTO bmsql_history (h_c_id, h_c_d_id, h_c_w_id, h_d_id, h_w_id, h_date, h_amount, h_data) VALUES (?, ?, ?, ?, ?, ?, ?, ?)` |
| — | 1635288 | 0 | — | 0.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt + ? WHERE s_w_id = ? AND s_i_id = ?` |
| — | 1635288 | 0 | — | 0.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_dist_info) VALUES (?, ?, ?, ?, ?, ?, ...` |
| — | 1597211 | 0 | — | 0.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| — | 1635298 | 0 | — | 0.0 | `INSERT INTO bmsql_oorder (o_id, o_d_id, o_w_id, o_c_id, o_entry_d, o_ol_cnt, o_all_local) VALUES (?, ?, ?, ?, ?, ?, ?)` |

共 15 条归一化语句；上表展示延迟最高的 15 条。

### TiDB-wh50（共 15 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 221709 | 0 | — | 0.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id DESC LIMIT 1` |
| — | 222915 | 0 | — | 0.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity < ? AND s_i_id IN (SELECT ol_i_id FROM ...` |
| — | 402880 | 0 | — | 0.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| — | 2338028 | 0 | — | 0.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt + ? WHERE s_w_id = ? AND s_i_id = ?` |
| — | 402880 | 0 | — | 0.0 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 2284601 | 0 | — | 0.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| — | 2338028 | 0 | — | 0.0 | `SELECT d_tax, d_next_o_id FROM bmsql_district WHERE d_w_id = ? AND d_id = ? FOR UPDATE` |
| — | 2284601 | 0 | — | 0.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| — | 402880 | 0 | — | 0.0 | `SELECT sum(ol_amount) AS sum_ol_amount FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 1504653 | 0 | — | 0.0 | `SELECT c_id FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_last = ? ORDER BY c_first` |
| — | 221709 | 0 | — | 0.0 | `SELECT ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ? ORDER BY ol_number` |
| — | 2338028 | 0 | — | 0.0 | `SELECT c_discount, c_last, c_credit, w_tax FROM bmsql_customer JOIN bmsql_warehouse ON (w_id = c_w_id) WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 2338028 | 0 | — | 0.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_dist_info) VALUES (?, ?, ?, ?, ?, ?, ...` |
| — | 221709 | 0 | — | 0.0 | `SELECT c_first, c_middle, c_last, c_balance FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 402880 | 0 | — | 0.0 | `UPDATE bmsql_oorder SET o_carrier_id = ? WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |

共 15 条归一化语句；上表展示延迟最高的 15 条。

### PostgreSQL-wh100（共 15 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 194309 | 0 | — | 0.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id DESC LIMIT 1` |
| — | 193581 | 0 | — | 0.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity < ? AND s_i_id IN (SELECT ol_i_id FROM ...` |
| — | 600868 | 0 | — | 0.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| — | 1994516 | 0 | — | 0.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| — | 1994524 | 0 | — | 0.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| — | 2039137 | 0 | — | 0.0 | `SELECT d_tax, d_next_o_id FROM bmsql_district WHERE d_w_id = ? AND d_id = ? FOR UPDATE` |
| — | 2039126 | 0 | — | 0.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_dist_info) VALUES (?, ?, ?, ?, ?, ?, ...` |
| — | 2039126 | 0 | — | 0.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt + ? WHERE s_w_id = ? AND s_i_id = ?` |
| — | 2039130 | 0 | — | 0.0 | `INSERT INTO bmsql_oorder (o_id, o_d_id, o_w_id, o_c_id, o_entry_d, o_ol_cnt, o_all_local) VALUES (?, ?, ?, ?, ?, ?, ?)` |
| — | 600867 | 0 | — | 0.0 | `DELETE FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? AND no_o_id = ?` |
| — | 1994513 | 0 | — | 0.0 | `SELECT c_first, c_middle, c_last, c_street_1, c_street_2, c_city, c_state, c_zip, c_phone, c_since, c_credit, c_credit_lim, c_discount, c_balance FROM bmsql_...` |
| — | 1312392 | 0 | — | 0.0 | `SELECT c_id FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_last = ? ORDER BY c_first` |
| — | 2039129 | 0 | — | 0.0 | `INSERT INTO bmsql_new_order (no_o_id, no_d_id, no_w_id) VALUES (?, ?, ?)` |
| — | 2039136 | 0 | — | 0.0 | `SELECT c_discount, c_last, c_credit, w_tax FROM bmsql_customer JOIN bmsql_warehouse ON (w_id = c_w_id) WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 1795245 | 0 | — | 0.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt + 1 WHERE c_w_id = ? AND c_d_id = ? AND...` |

共 15 条归一化语句；上表展示延迟最高的 15 条。

### MySQL-wh100（共 15 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 124204 | 0 | — | 0.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity < ? AND s_i_id IN (SELECT ol_i_id FROM ...` |
| — | 124667 | 0 | — | 0.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id DESC LIMIT 1` |
| — | 842341 | 0 | — | 0.0 | `SELECT c_id FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_last = ? ORDER BY c_first` |
| — | 248329 | 0 | — | 0.0 | `UPDATE bmsql_customer SET c_balance = c_balance + ?, c_delivery_cnt = c_delivery_cnt + 1 WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 248329 | 0 | — | 0.0 | `UPDATE bmsql_oorder SET o_carrier_id = ? WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| — | 248329 | 0 | — | 0.0 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 127997 | 0 | — | 0.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt + 1, c_data = ? WHERE c_w_id = ? AND c_...` |
| — | 1152227 | 0 | — | 0.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt + 1 WHERE c_w_id = ? AND c_d_id = ? AND...` |
| — | 1280224 | 0 | — | 0.0 | `INSERT INTO bmsql_history (h_c_id, h_c_d_id, h_c_w_id, h_d_id, h_w_id, h_date, h_amount, h_data) VALUES (?, ?, ?, ?, ?, ?, ?, ?)` |
| — | 248332 | 0 | — | 0.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| — | 1280242 | 0 | — | 0.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| — | 1309673 | 0 | — | 0.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_dist_info) VALUES (?, ?, ?, ?, ?, ?, ...` |
| — | 1309691 | 0 | — | 0.0 | `INSERT INTO bmsql_oorder (o_id, o_d_id, o_w_id, o_c_id, o_entry_d, o_ol_cnt, o_all_local) VALUES (?, ?, ?, ?, ?, ?, ?)` |
| — | 124667 | 0 | — | 0.0 | `SELECT ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ? ORDER BY ol_number` |
| — | 1309674 | 0 | — | 0.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt + ? WHERE s_w_id = ? AND s_i_id = ?` |

共 15 条归一化语句；上表展示延迟最高的 15 条。

### TiDB-wh100（共 15 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 223157 | 0 | — | 0.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id DESC LIMIT 1` |
| — | 224257 | 0 | — | 0.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity < ? AND s_i_id IN (SELECT ol_i_id FROM ...` |
| — | 404155 | 0 | — | 0.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| — | 2351502 | 0 | — | 0.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt + ? WHERE s_w_id = ? AND s_i_id = ?` |
| — | 404154 | 0 | — | 0.0 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 2298284 | 0 | — | 0.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| — | 2351546 | 0 | — | 0.0 | `SELECT d_tax, d_next_o_id FROM bmsql_district WHERE d_w_id = ? AND d_id = ? FOR UPDATE` |
| — | 2298282 | 0 | — | 0.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| — | 2351544 | 0 | — | 0.0 | `SELECT c_discount, c_last, c_credit, w_tax FROM bmsql_customer JOIN bmsql_warehouse ON (w_id = c_w_id) WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 404154 | 0 | — | 0.0 | `SELECT sum(ol_amount) AS sum_ol_amount FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 1513271 | 0 | — | 0.0 | `SELECT c_id FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_last = ? ORDER BY c_first` |
| — | 223156 | 0 | — | 0.0 | `SELECT ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ? ORDER BY ol_number` |
| — | 2351501 | 0 | — | 0.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_dist_info) VALUES (?, ?, ?, ?, ?, ?, ...` |
| — | 223162 | 0 | — | 0.0 | `SELECT c_first, c_middle, c_last, c_balance FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 404155 | 0 | — | 0.0 | `UPDATE bmsql_oorder SET o_carrier_id = ? WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |

共 15 条归一化语句；上表展示延迟最高的 15 条。

## 单库报告索引

1. **PostgreSQL-wh50** — `tpcc-postgresql-wh50-stress-1h-20260922003204` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tpcc-postgresql-wh50-stress-1h-20260922003204/report.md
2. **MySQL-wh50** — `tpcc-mysql-wh50-stress-1h-20260922015005` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tpcc-mysql-wh50-stress-1h-20260922015005/report.md
3. **TiDB-wh50** — `tpcc-tidb-wh50-stress-1h-20260922060936` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tpcc-tidb-wh50-stress-1h-20260922060936/report.md
4. **PostgreSQL-wh100** — `tpcc-postgresql-wh100-stress-1h-20260923021353` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tpcc-postgresql-wh100-stress-1h-20260923021353/report.md
5. **MySQL-wh100** — `tpcc-mysql-wh100-stress-1h-20260923065732` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tpcc-mysql-wh100-stress-1h-20260923065732/report.md
6. **TiDB-wh100** — `tpcc-tidb-wh100-stress-1h-20260923081253` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tpcc-tidb-wh100-stress-1h-20260923081253/report.md
