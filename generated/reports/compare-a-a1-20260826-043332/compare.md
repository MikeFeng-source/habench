# 跨库性能对比报告

- **生成时间**：2026-08-26 12:33:33 +0800
- **样本数**：2

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 压测场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 TPS | 平均 TPS | 峰值 tpmC | 平均 tpmC | 平均 SQL ops/s | 峰值 SQL ops/s | SELECT/INSERT/UPDATE/DELETE avg | 语句延迟 Max avg/peak ms | 语句条数 | RTO | RPO(行) | 校验 | 故障类型 | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| PostgreSQL | PostgreSQL | TPC-C · 压力 · wh=10 | 压力测试（不限速，测极限吞吐） | sutThreads=40 | 10.110.105.75:5432 | 553 ms（跳过灌数，仅检查已有 schema） | 10 仓（TPC-C warehouses） | 269.2 | 154.5 | 5718.0 | 4084.2 | 1564.2 | 3361.0 | 1013.0/229.9/312.1/9.2 | 4349.5/6454.0 | 30 | — | 0 | PASS | — | 通过（峰值 TPS 269.2，平均 TPS 154.5） | [report.html](/data/fyx/benchmark/generated/reports/tpcc-postgresql-wh10-stress-1h-20260826023413/report.html) |
| MySQL | MySQL | TPC-C · 压力 · wh=10 | 压力测试（不限速，测极限吞吐） | sutThreads=40 | 10.110.105.75:3306 | 3.7 s（跳过灌数，仅检查已有 schema） | 10 仓（TPC-C warehouses） | 203.1 | 125.9 | 4722.0 | 3269.6 | 1364.8 | 2622.6 | 861.1/185.3/296.3/22.2 | 4303.9/7099.5 | 30 | — | 0 | PASS | — | 通过（峰值 TPS 203.1，平均 TPS 125.9） | [report.html](/data/fyx/benchmark/generated/reports/tpcc-mysql-wh10-stress-1h-20260826033353/report.html) |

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
| PostgreSQL | 1 | 5.5 / 6.4 | 7.6 / 7.7 | 4.60 KB/s · peak 182.53 KB/s | 13.83 MB/s · peak 37.41 MB/s |
| MySQL | 1 | 5.6 / 6.8 | 7.7 / 7.8 | 280.78 KB/s · peak 17.28 MB/s | 33.99 MB/s · peak 64.10 MB/s |

CPU/内存/磁盘 IO 来自各单库 `host_metrics/*/metrics.csv`（跨主机样本合并后的 avg/max）。

## 数据目录占用对比

| 库 / 标签 | 初始目录 | 结束目录 | 目录增长 | 写入 IO（累计） | 压缩比 |
| --- | --- | --- | --- | --- | --- |
| PostgreSQL | 0 B | 0 B | 0 B | 47.94 GB | 不适用（非纯 insert） |
| MySQL | 0 B | 0 B | 0 B | 117.67 GB | 不适用（非纯 insert） |

目录占用来自 `datadir_size.json`；mixed OLTP 不计算压缩比。写入 IO 为压测窗口磁盘写字节累计（有主机指标时）。

## 节点硬件配置（摘自各库报告）

### PostgreSQL

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 57Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |

### MySQL

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 58Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |

## 语句统计（各库 Top by 平均延迟）

### PostgreSQL（共 30 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 23283 | 0 | — | 1.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity < ? AND s_i_id IN (SELECT ol_i_id FROM ...` |
| — | 23020 | 0 | — | 1.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id DESC LIMIT 1` |
| — | 38473 | 0 | — | 1.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| — | 244869 | 0 | — | 10.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_dist_info) VALUES (?, ?, ?, ?, ?, ?, ...` |
| — | 244869 | 0 | — | 10.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt + ? WHERE s_w_id = ? AND s_i_id = ?` |
| — | 38473 | 0 | — | 1.0 | `DELETE FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? AND no_o_id = ?` |
| — | 244877 | 0 | — | 1.0 | `SELECT d_tax, d_next_o_id FROM bmsql_district WHERE d_w_id = ? AND d_id = ? FOR UPDATE` |
| — | 38473 | 0 | — | 10.0 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 38473 | 0 | — | 1.0 | `SELECT sum(ol_amount) AS sum_ol_amount FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 237689 | 0 | — | 1.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| — | 23020 | 0 | — | 10.0 | `SELECT ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ? ORDER BY ol_number` |
| — | 38473 | 0 | — | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance + ?, c_delivery_cnt = c_delivery_cnt + 1 WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 38473 | 0 | — | 1.0 | `UPDATE bmsql_oorder SET o_carrier_id = ? WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| — | 244877 | 0 | — | 1.0 | `SELECT c_discount, c_last, c_credit, w_tax FROM bmsql_customer JOIN bmsql_warehouse ON (w_id = c_w_id) WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 237688 | 0 | — | 1.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |

共 30 条归一化语句；上表展示延迟最高的 15 条。

### MySQL（共 30 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 18558 | 0 | — | 1.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity < ? AND s_i_id IN (SELECT ol_i_id FROM ...` |
| — | 18738 | 0 | — | 1.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id DESC LIMIT 1` |
| — | 94891 | 0 | — | 1.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| — | 94888 | 0 | — | 10.0 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 195448 | 0 | — | 10.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt + ? WHERE s_w_id = ? AND s_i_id = ?` |
| — | 94889 | 0 | — | 1.0 | `UPDATE bmsql_oorder SET o_carrier_id = ? WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| — | 125800 | 0 | — | 2.6 | `SELECT c_id FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_last = ? ORDER BY c_first` |
| — | 191428 | 0 | — | 1.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| — | 195448 | 0 | — | 0.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_dist_info) VALUES (?, ?, ?, ?, ?, ?, ...` |
| — | 94888 | 0 | — | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance + ?, c_delivery_cnt = c_delivery_cnt + 1 WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| — | 19735 | 0 | — | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt + 1, c_data = ? WHERE c_w_id = ? AND c_...` |
| — | 171690 | 0 | — | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt + 1 WHERE c_w_id = ? AND c_d_id = ? AND...` |
| — | 191428 | 0 | — | 1.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| — | 195456 | 0 | — | 1.0 | `SELECT d_tax, d_next_o_id FROM bmsql_district WHERE d_w_id = ? AND d_id = ? FOR UPDATE` |
| — | 18738 | 0 | — | 10.0 | `SELECT ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ? ORDER BY ol_number` |

共 30 条归一化语句；上表展示延迟最高的 15 条。

## 单库报告索引

1. **PostgreSQL** — `tpcc-postgresql-wh10-stress-1h-20260826023413` — /data/fyx/benchmark/generated/reports/tpcc-postgresql-wh10-stress-1h-20260826023413/report.md
2. **MySQL** — `tpcc-mysql-wh10-stress-1h-20260826033353` — /data/fyx/benchmark/generated/reports/tpcc-mysql-wh10-stress-1h-20260826033353/report.md
