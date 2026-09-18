# 跨库性能对比报告

- **生成时间**：2026-08-28 08:45:06 +0800
- **样本数**：7

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 压测场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 TPS（仅成功） | 平均 TPS（仅成功） | 平均 tpmC（仅成功） | Overall tpmC | 失败数（驱动） | 失败率（驱动） | 平均 SQL ops/s | 峰值 SQL ops/s | SELECT/INSERT/UPDATE/DELETE avg | 语句延迟 Max avg/peak ms | 语句条数 | RTO | RPO(行) | 校验 | 故障类型 | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| PostgreSQL | PostgreSQL | TPC-C · 压力 · wh=10 | 压力测试（不限速，测极限吞吐） | sutThreads=40 | 10.110.105.75:5432 | 537 ms（跳过灌数，仅检查已有 schema） | 10 仓（TPC-C warehouses） | 501.2 | 361.7 | 9514.6 | 9514.6 | 22 | 0.00% | 3473.8 | 6044.6 | 2257.2/516.5/685.4/14.6 | 2076.1/3201.0 | 30 | — | 0 | PASS | — | 通过（峰值 TPS 361.7，平均 TPS 361.7，tpmC 9515） | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-postgresql-wh10-stress-1h-20260826043353/report.html) |
| MySQL | MySQL | TPC-C · 压力 · wh=10 | 压力测试（不限速，测极限吞吐） | sutThreads=40 | 10.110.105.75:3306 | 3.5 s（跳过灌数，仅检查已有 schema） | 10 仓（TPC-C warehouses） | 356.2 | 256.2 | 6651.2 | 6651.2 | 0 | 0.00% | 2664.1 | 4410.5 | 1681.7/362.7/577.2/42.4 | 2419.5/3768.7 | 30 | — | 0 | PASS | — | 通过（峰值 TPS 256.2，平均 TPS 256.2，tpmC 6651） | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-mysql-wh10-stress-1h-20260826053332/report.html) |
| TiDB | TiDB | TPC-C · 压力 · wh=10 | 压力测试（不限速，测极限吞吐） | sutThreads=40 | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 | 5.6 s（含建表/灌数） | 10 仓（TPC-C warehouses） | 900.0 | 481.2 | 12620.6 | 12620.6 | 2 | 0.00% | 5009.9 | 11073.9 | 3201.2/710.3/1048.0/55.6 | 477.3/14999.7 | 30 | — | 0 | PASS | — | 通过（峰值 TPS 481.2，平均 TPS 481.2，tpmC 12621） | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-tidb-wh10-stress-1h-20260826071741/report.html) |
| KaiwuDB | KaiwuDB | TPC-C · 压力 · wh=10 | 压力测试（不限速，测极限吞吐） | sutThreads=40 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | 3.1 s（跳过灌数，仅检查已有 schema） | 10 仓（TPC-C warehouses） | 214.4 | 161.5 | 4205.5 | 4205.5 | 41 | 0.01% | 1756.7 | 2841.7 | 1098.7/230.5/392.2/35.4 | 2190.0/3774.5 | 30 | — | 0 | PASS | — | 通过（峰值 TPS 161.5，平均 TPS 161.5，tpmC 4206） | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-kaiwudb-wh10-stress-1h-20260826081730/report.html) |
| OceanBase | OceanBase | TPC-C · 压力 · wh=10 | 压力测试（不限速，测极限吞吐） | sutThreads=40 | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 | 2.8 s（跳过灌数，仅检查已有 schema） | 10 仓（TPC-C warehouses） | 582.0 | 505.9 | 13053.0 | 13053.0 | 3340 | 0.19% | 5452.4 | 7349.1 | 3405.6/718.1/1219.3/109.5 | 509.9/946.5 | 30 | — | 0 | PASS | — | 通过（峰值 TPS 505.9，平均 TPS 505.9，tpmC 13053） | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-oceanbase-wh10-stress-1h-20260826091718/report.html) |
| CockroachDB | CockroachDB | TPC-C · 压力 · wh=10 | 压力测试（不限速，测极限吞吐） | sutThreads=40 | 10.110.105.75:26367, 10.110.105.76:26368, 10.110.105.77:26369 | 3.2 s（跳过灌数，仅检查已有 schema） | 10 仓（TPC-C warehouses） | 278.4 | 259.8 | 6615.4 | 6615.4 | 4355634 | 82.93% | 2687.2 | 3644.0 | 1670.8/325.2/631.1/60.1 | 349.9/635.0 | 30 | — | 0 | PASS | — | 通过（峰值 TPS 259.8，平均 TPS 259.8，tpmC 6615，失败率 82.9%） | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-cockroachdb-wh10-stress-1h-20260826101706/report.html) |
| Yugabyte | YugabyteDB | TPC-C · 压力 · wh=10 | 压力测试（不限速，测极限吞吐） | sutThreads=40 | 10.110.105.75:5433, 10.110.105.76:5433, 10.110.105.77:5433 | 6.8 s（含建表/灌数） | 10 仓（TPC-C warehouses） | 440.9 | 405.7 | 10490.4 | 10490.4 | 13 | 0.00% | 4410.5 | 5629.8 | 2750.6/578.1/990.5/91.3 | 869.4/15155.5 | 30 | — | 0 | PASS | — | 通过（峰值 TPS 405.7，平均 TPS 405.7，tpmC 10490） | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-yugabyte-wh10-stress-1h-20260826112937/report.html) |

## 说明

- **峰值 / 平均 TPS**：压力报告取窗口 max/avg；稳态/HA 报告若无窗口则回退到 RTO 基线。
- **峰值 / 平均 tpmC**：TPC-C 的 New-Order/分钟（≡ NOPM）；无 TPC-C 数据时为 —。
- **SQL ops / 延迟**：来自单库 `driver_sql.json`（或报告内发压端 SQL 指标表）；mixed OLTP 时常 SQL ops > TPS。
- **语句条数**：来自单库 `statements.json`（发压端 JDBC 归一化语句）；无 sidecar 时为 0。
- **初始化**：PREPARING 墙钟时长。若标注「跳过灌数」表示库中已有 schema，本次未重新灌数（短耗时是检查开销，不是装数时间）。「含建表/灌数」才是真实装数。

## TPS 叠加图（相对时间对齐）

![TPS overlay](./tps_overlay.png)

粗线为约 3 分钟中心滑动均值（默认）；可用 `--overlay-smooth-window N` 调整，`--overlay-raw` 关闭平滑。

## 主机资源使用对比（压测窗口）

| 库 / 标签 | 采集主机数 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- | --- |
| PostgreSQL | 1 | 9.8 / 10.7 | 7.8 / 7.9 | 4.08 KB/s · peak 11.97 KB/s | 22.56 MB/s · peak 55.37 MB/s |
| MySQL | 1 | 3.5 / 40.9 | 6.6 / 9.0 | 323.72 KB/s · peak 250.16 MB/s | 8.69 MB/s · peak 124.47 MB/s |
| TiDB | 3 | 13.2 / 40.9 | 7.1 / 9.0 | 2.65 MB/s · peak 250.15 MB/s | 22.20 MB/s · peak 63.92 MB/s |
| KaiwuDB | 3 | 7.3 / 10.7 | 5.2 / 7.1 | 4.02 KB/s · peak 34.70 KB/s | 13.43 MB/s · peak 48.79 MB/s |
| OceanBase | 3 | 5.1 / 9.6 | 5.2 / 6.4 | 13.36 MB/s · peak 95.12 MB/s | 10.46 MB/s · peak 30.84 MB/s |
| CockroachDB | 3 | 7.3 / 9.7 | 5.2 / 6.4 | 87.08 KB/s · peak 13.63 MB/s | 26.81 MB/s · peak 51.54 MB/s |
| Yugabyte | 3 | 9.8 / 13.1 | 5.3 / 6.6 | 5.37 KB/s · peak 844.21 KB/s | 10.67 MB/s · peak 43.75 MB/s |

CPU/内存/磁盘 IO 来自各单库 `host_metrics/*/metrics.csv`（跨主机样本合并后的 avg/max）。

## 数据目录占用对比

| 库 / 标签 | 初始目录 | 结束目录 | 目录增长 | 写入 IO（累计） | 压缩比 |
| --- | --- | --- | --- | --- | --- |
| PostgreSQL | 0 B | 0 B | 0 B | 78.32 GB | 不适用（非纯 insert） |
| MySQL | 0 B | 0 B | 0 B | 632.27 GB | 不适用（非纯 insert） |
| TiDB | 0 B | 0 B | 0 B | 231.42 GB | 不适用（非纯 insert） |
| KaiwuDB | 0 B | 0 B | 0 B | 139.88 GB | 不适用（非纯 insert） |
| OceanBase | 0 B | 0 B | 0 B | 108.91 GB | 不适用（非纯 insert） |
| CockroachDB | 0 B | 0 B | 0 B | 279.32 GB | 不适用（非纯 insert） |
| Yugabyte | 0 B | 0 B | 0 B | 111.17 GB | 不适用（非纯 insert） |

目录占用来自 `datadir_size.json`；mixed OLTP 不计算压缩比。写入 IO 为压测窗口磁盘写字节累计（有主机指标时）。

### OceanBase clog 说明

`clog` 是 redo/提交日志（类似 WAL），部署时 **预分配** 可达数百 GB/节点，不是业务数据。本批 ※ 为整树 `du`（含 clog），体积虚高；正式对比只看 `data/sstable` + `data/slog`。

## 语句统计（各库 Top by 平均延迟）

### PostgreSQL（共 30 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 52531 | 0 | — | 1.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity < ? AND s_i_id IN (SELECT ol_i_id FROM ...` |
| — | 61104 | 0 | — | 1.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| — | 52275 | 0 | — | 1.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id DESC LIMIT 1` |
| — | 547099 | 0 | — | 10.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_dist_info) VALUES (?, ?, ?, ?, ?, ?, ...` |
| — | 547099 | 0 | — | 10.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt + ? WHERE s_w_id = ? AND s_i_id = ?` |
| — | 61103 | 0 | — | 1.0 | `DELETE FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? AND no_o_id = ?` |
| — | 547101 | 0 | — | 1.0 | `SELECT d_tax, d_next_o_id FROM bmsql_district WHERE d_w_id = ? AND d_id = ? FOR UPDATE` |
| — | 537543 | 0 | — | 1.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| — | 52275 | 0 | — | 10.0 | `SELECT ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ? ORDER BY ol_number` |
| — | 61103 | 0 | — | 1.0 | `UPDATE bmsql_oorder SET o_carrier_id = ? WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| — | 547101 | 0 | — | 1.0 | `SELECT c_discount, c_last, c_credit, w_tax FROM bmsql_customer JOIN bmsql_warehouse ON (w_id = c_w_id) WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 537543 | 0 | — | 1.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| — | 61103 | 0 | — | 10.0 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 547101 | 0 | — | 1.0 | `INSERT INTO bmsql_oorder (o_id, o_d_id, o_w_id, o_c_id, o_entry_d, o_ol_cnt, o_all_local) VALUES (?, ?, ?, ?, ?, ?, ?)` |
| — | 354137 | 0 | — | 2.5 | `SELECT c_id FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_last = ? ORDER BY c_first` |

共 30 条归一化语句；上表展示延迟最高的 15 条。

### MySQL（共 30 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 36709 | 0 | — | 1.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity < ? AND s_i_id IN (SELECT ol_i_id FROM ...` |
| — | 36254 | 0 | — | 1.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id DESC LIMIT 1` |
| — | 181830 | 0 | — | 1.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| — | 181830 | 0 | — | 10.0 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 382446 | 0 | — | 10.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt + ? WHERE s_w_id = ? AND s_i_id = ?` |
| — | 181830 | 0 | — | 1.0 | `UPDATE bmsql_oorder SET o_carrier_id = ? WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| — | 246504 | 0 | — | 1.8 | `SELECT c_id FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_last = ? ORDER BY c_first` |
| — | 181830 | 0 | — | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance + ?, c_delivery_cnt = c_delivery_cnt + 1 WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 374161 | 0 | — | 1.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| — | 382446 | 0 | — | 0.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_dist_info) VALUES (?, ?, ?, ?, ?, ?, ...` |
| — | 337104 | 0 | — | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt + 1 WHERE c_w_id = ? AND c_d_id = ? AND...` |
| — | 37057 | 0 | — | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt + 1, c_data = ? WHERE c_w_id = ? AND c_...` |
| — | 374161 | 0 | — | 1.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| — | 382446 | 0 | — | 1.0 | `SELECT d_tax, d_next_o_id FROM bmsql_district WHERE d_w_id = ? AND d_id = ? FOR UPDATE` |
| — | 36254 | 0 | — | 10.0 | `SELECT ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ? ORDER BY ol_number` |

共 30 条归一化语句；上表展示延迟最高的 15 条。

### TiDB（共 30 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 68745 | 0 | — | 1.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id DESC LIMIT 1` |
| — | 69210 | 0 | — | 1.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity < ? AND s_i_id IN (SELECT ol_i_id FROM ...` |
| — | 227833 | 0 | — | 1.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| — | 710356 | 0 | — | 1.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| — | 725712 | 0 | — | 1.0 | `SELECT d_tax, d_next_o_id FROM bmsql_district WHERE d_w_id = ? AND d_id = ? FOR UPDATE` |
| — | 227832 | 0 | — | 10.0 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 725690 | 0 | — | 10.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt + ? WHERE s_w_id = ? AND s_i_id = ?` |
| — | 725688 | 0 | — | 0.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_dist_info) VALUES (?, ?, ?, ?, ?, ?, ...` |
| — | 68745 | 0 | — | 10.0 | `SELECT ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ? ORDER BY ol_number` |
| — | 710355 | 0 | — | 1.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| — | 227832 | 0 | — | 1.0 | `UPDATE bmsql_oorder SET o_carrier_id = ? WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| — | 227832 | 0 | — | 1.0 | `SELECT sum(ol_amount) AS sum_ol_amount FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 227833 | 0 | — | 1.0 | `DELETE FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? AND no_o_id = ?` |
| — | 467528 | 0 | — | 2.4 | `SELECT c_id FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_last = ? ORDER BY c_first` |
| — | 725712 | 0 | — | 1.0 | `SELECT c_discount, c_last, c_credit, w_tax FROM bmsql_customer JOIN bmsql_warehouse ON (w_id = c_w_id) WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |

共 30 条归一化语句；上表展示延迟最高的 15 条。

### KaiwuDB（共 30 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 23223 | 0 | — | 1.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity < ? AND s_i_id IN (SELECT ol_i_id FROM ...` |
| — | 23062 | 264 | — | 1.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id DESC LIMIT 1` |
| — | 236640 | 1685 | — | 1.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| — | 242484 | 1 | — | 10.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt + ? WHERE s_w_id = ? AND s_i_id = ?` |
| — | 242482 | 0 | — | 10.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_dist_info) VALUES (?, ?, ?, ?, ?, ?, ...` |
| — | 238330 | 0 | — | 1.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| — | 257370 | 0 | — | 1.0 | `SELECT d_tax, d_next_o_id FROM bmsql_district WHERE d_w_id = ? AND d_id = ? FOR UPDATE` |
| — | 242665 | 14703 | — | 1.0 | `SELECT c_discount, c_last, c_credit, w_tax FROM bmsql_customer JOIN bmsql_warehouse ON (w_id = c_w_id) WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 149062 | 17 | — | 1.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| — | 149062 | 0 | — | 1.0 | `DELETE FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? AND no_o_id = ?` |
| — | 149049 | 10 | — | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance + ?, c_delivery_cnt = c_delivery_cnt + 1 WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 149062 | 0 | — | 10.0 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 23062 | 0 | — | 10.0 | `SELECT ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ? ORDER BY ol_number` |
| — | 149062 | 0 | — | 1.0 | `UPDATE bmsql_oorder SET o_carrier_id = ? WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| — | 149059 | 0 | — | 1.0 | `SELECT sum(ol_amount) AS sum_ol_amount FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |

共 30 条归一化语句；上表展示延迟最高的 15 条。

### OceanBase（共 30 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 736461 | 0 | — | 1.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| — | 751998 | 0 | — | 1.0 | `SELECT d_tax, d_next_o_id FROM bmsql_district WHERE d_w_id = ? AND d_id = ? FOR UPDATE` |
| — | 751984 | 0 | — | 10.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt + ? WHERE s_w_id = ? AND s_i_id = ?` |
| — | 459451 | 0 | — | 1.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| — | 71304 | 0 | — | 1.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity < ? AND s_i_id IN (SELECT ol_i_id FROM ...` |
| — | 736458 | 0 | — | 1.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| — | 71282 | 0 | — | 1.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id DESC LIMIT 1` |
| — | 459450 | 0 | — | 1.0 | `DELETE FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? AND no_o_id = ?` |
| — | 71282 | 0 | — | 10.0 | `SELECT ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ? ORDER BY ol_number` |
| — | 459449 | 0 | — | 10.0 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 751983 | 0 | — | 0.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_dist_info) VALUES (?, ?, ?, ?, ?, ?, ...` |
| — | 459449 | 0 | — | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance + ?, c_delivery_cnt = c_delivery_cnt + 1 WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 736457 | 0 | — | 1.0 | `SELECT c_first, c_middle, c_last, c_street_1, c_street_2, c_city, c_state, c_zip, c_phone, c_since, c_credit, c_credit_lim, c_discount, c_balance FROM bmsql_...` |
| — | 751998 | 0 | — | 1.0 | `SELECT c_discount, c_last, c_credit, w_tax FROM bmsql_customer JOIN bmsql_warehouse ON (w_id = c_w_id) WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 71283 | 0 | — | 1.0 | `SELECT c_first, c_middle, c_last, c_balance FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |

共 30 条归一化语句；上表展示延迟最高的 15 条。

### CockroachDB（共 30 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 48317 | 162950 | — | 1.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity < ? AND s_i_id IN (SELECT ol_i_id FROM ...` |
| — | 38814 | 5161 | — | 1.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id DESC LIMIT 1` |
| — | 272697 | 37195 | — | 9.6 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt + ? WHERE s_w_id = ? AND s_i_id = ?` |
| — | 260281 | 173286 | — | 1.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| — | 245356 | 27909 | — | 9.5 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_dist_info) VALUES (?, ?, ?, ?, ?, ?, ...` |
| — | 390263 | 30012 | — | 1.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| — | 426888 | 88534 | — | 1.0 | `SELECT c_discount, c_last, c_credit, w_tax FROM bmsql_customer JOIN bmsql_warehouse ON (w_id = c_w_id) WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 497286 | 1680254 | — | 1.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| — | 238146 | 3560 | — | 10.0 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 251231 | 9050 | — | 1.0 | `DELETE FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? AND no_o_id = ?` |
| — | 515422 | 1713257 | — | 1.0 | `SELECT d_tax, d_next_o_id FROM bmsql_district WHERE d_w_id = ? AND d_id = ? FOR UPDATE` |
| — | 246000 | 5231 | — | 1.0 | `UPDATE bmsql_oorder SET o_carrier_id = ? WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| — | 234151 | 3995 | — | 1.0 | `SELECT sum(ol_amount) AS sum_ol_amount FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 37728 | 1086 | — | 9.8 | `SELECT ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ? ORDER BY ol_number` |
| — | 35939 | 388 | — | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt + 1, c_data = ? WHERE c_w_id = ? AND c_...` |

共 30 条归一化语句；上表展示延迟最高的 15 条。

### Yugabyte（共 30 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 57224 | 13 | — | 1.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id DESC LIMIT 1` |
| — | 603209 | 0 | — | 10.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt + ? WHERE s_w_id = ? AND s_i_id = ?` |
| — | 603206 | 0 | — | 10.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_dist_info) VALUES (?, ?, ?, ?, ?, ?, ...` |
| — | 57042 | 0 | — | 1.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity < ? AND s_i_id IN (SELECT ol_i_id FROM ...` |
| — | 603223 | 0 | — | 1.0 | `SELECT d_tax, d_next_o_id FROM bmsql_district WHERE d_w_id = ? AND d_id = ? FOR UPDATE` |
| — | 589030 | 0 | — | 1.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| — | 380749 | 0 | — | 1.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| — | 380745 | 0 | — | 1.0 | `UPDATE bmsql_oorder SET o_carrier_id = ? WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| — | 589023 | 0 | — | 1.0 | `INSERT INTO bmsql_history (h_c_id, h_c_d_id, h_c_w_id, h_d_id, h_w_id, h_date, h_amount, h_data) VALUES (?, ?, ?, ?, ?, ?, ?, ?)` |
| — | 603219 | 0 | — | 1.0 | `INSERT INTO bmsql_oorder (o_id, o_d_id, o_w_id, o_c_id, o_entry_d, o_ol_cnt, o_all_local) VALUES (?, ?, ?, ?, ?, ?, ?)` |
| — | 589028 | 0 | — | 1.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| — | 380745 | 0 | — | 10.0 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 597201 | 0 | — | 1.0 | `SELECT s_quantity, s_data, s_dist_01, s_dist_02, s_dist_03, s_dist_04, s_dist_05, s_dist_06, s_dist_07, s_dist_08, s_dist_09, s_dist_10 FROM bmsql_stock WHER...` |
| — | 589026 | 0 | — | 1.0 | `SELECT c_first, c_middle, c_last, c_street_1, c_street_2, c_city, c_state, c_zip, c_phone, c_since, c_credit, c_credit_lim, c_discount, c_balance FROM bmsql_...` |
| — | 603222 | 0 | — | 1.0 | `SELECT c_discount, c_last, c_credit, w_tax FROM bmsql_customer JOIN bmsql_warehouse ON (w_id = c_w_id) WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |

共 30 条归一化语句；上表展示延迟最高的 15 条。

## 单库报告索引

1. **PostgreSQL** — `tpcc-postgresql-wh10-stress-1h-20260826043353` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-postgresql-wh10-stress-1h-20260826043353/report.md
2. **MySQL** — `tpcc-mysql-wh10-stress-1h-20260826053332` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-mysql-wh10-stress-1h-20260826053332/report.md
3. **TiDB** — `tpcc-tidb-wh10-stress-1h-20260826071741` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-tidb-wh10-stress-1h-20260826071741/report.md
4. **KaiwuDB** — `tpcc-kaiwudb-wh10-stress-1h-20260826081730` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-kaiwudb-wh10-stress-1h-20260826081730/report.md
5. **OceanBase** — `tpcc-oceanbase-wh10-stress-1h-20260826091718` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-oceanbase-wh10-stress-1h-20260826091718/report.md
6. **CockroachDB** — `tpcc-cockroachdb-wh10-stress-1h-20260826101706` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-cockroachdb-wh10-stress-1h-20260826101706/report.md
7. **Yugabyte** — `tpcc-yugabyte-wh10-stress-1h-20260826112937` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-yugabyte-wh10-stress-1h-20260826112937/report.md
