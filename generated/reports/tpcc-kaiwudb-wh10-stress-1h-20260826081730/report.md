# HABenchmark 压力性能测试报告：tpcc-kaiwudb-wh10-stress-1h

- **生成时间**：2026-08-27 11:40:41 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`tpcc-kaiwudb-wh10-stress-1h-20260826081730`
- **压测场景**：TPC-C · 压力 · wh=10
- **run_id**：`tpcc-kaiwudb-wh10-stress-1h-20260826081730`
- **source_ref**：`/home/blackhole/project/go/src/github.com/benchmark/generated/compare/tpcc/tpcc-kaiwudb-wh10-stress-1h.yaml`
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过（峰值 TPS 161.5，平均 TPS 161.5，tpmC 4206）**
- **说明**：不限速满速发压；结论须写明 TPS。本实验未启用一致性校验。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

![tpmC 时序](./report_tpmc.png)

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | KaiwuDB |
| 数据库版本 | — |
| 连接策略 | multi-host |
| JDBC URL | `jdbc:postgresql://10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269/defaultdb?sslmode=disable&loadBalanceHosts=true&targetServerType=any&connectTimeout=2&loginTimeout=2&socketTimeout=30` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 3 |
| 连接地址（主机:端口） | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 |
| 发压并发 | sutThreads=40 |
| 连接分配说明 | multi-host 负载均衡；发压并发合计 40，下表按节点均分（≈）。 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | cluster-n1 | root | 10.110.105.75:26267 | ≈14 |
| 2 | cluster-n2 | root | 10.110.105.76:26268 | ≈13 |
| 3 | cluster-n3 | root | 10.110.105.77:26269 | ≈13 |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 压测场景 | TPC-C · 压力 · wh=10 |
| 测试类型 | 压力测试（不限速，测极限吞吐） |
| 限速 | 关闭（无限流 / 满速发压） |
| propertiesFile | ../../generated/compare/tpcc/props.kaiwudb.wh10.stress |
| prepareSchema | 是 |
| warehouses | 10 |
| 阶段时长 | load=0s · warmup=120s · run=3450s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 3.1 s（跳过灌数，仅检查已有 schema） |
| 初始化数据量 | **10** 仓（TPC-C warehouses） |
| 是否建表/灌数 | prepareSchema=true（已有数据，本次跳过灌数） |

## 3. 数据库节点硬件配置

未采集节点硬件信息。

## 4. 主机资源使用（压测过程）

![CPU](./host_cpu.png)

![Memory](./host_mem.png)

![Disk IO](./host_disk_io.png)

| 主机 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- |
| server75 | 8.5 / 10.0 | 6.3 / 7.1 | 4.08 KB/s · peak 34.70 KB/s | 14.20 MB/s · peak 48.08 MB/s |
| server76 | 9.1 / 10.7 | 5.1 / 5.8 | 4.00 KB/s · peak 4.39 KB/s | 11.92 MB/s · peak 48.79 MB/s |
| worker77 | 4.4 / 10.5 | 4.2 / 5.0 | 3.99 KB/s · peak 4.39 KB/s | 14.18 MB/s · peak 47.62 MB/s |

## 5. 数据目录占用

- **初始目录大小**（prepare/drop 之后）：0 B
- **结束目录大小**：0 B
- **目录增长**（结束 − 初始）：0 B
- **压缩比**：不适用（当前负载为 `non-insert`；非纯 insert 场景不计算压缩比，仅给出目录使用情况）

| 主机 | 初始目录 | 结束目录 | 目录增长 | 数据盘 |
| --- | --- | --- | --- | --- |
| server75 | 0 B | 0 B | 0 B | sdc |
| server76 | 0 B | 0 B | 0 B | dm-0 |
| worker77 | 0 B | 0 B | 0 B | dm-1 |

## 6. 性能结果

| 指标 | 值 |
| --- | --- |
| 平均 TPS（窗口 · 驱动计数，含失败） | 156.5 |
| 峰值 TPS（窗口 max · 含失败） | 214.4 |
| 最低 TPS（窗口 min · 含失败） | 113.0 |
| 采样点数 | 699 |
| **平均 TPS（窗口 · 仅成功）** | 161.5 |
| **平均 tpmC（窗口 · 仅成功 New-Order）** | 4205.5 |
| 失败事务数（全程驱动） | 41 |
| 失败率（全程驱动） | 0.01% |
| 成功事务数（全程 post_success） | 557320 |
| 驱动 Total Ops | 557361 |

## 7. Transaction Latency (seconds, EWMA)

与 Console「TPC-C」页同名表一致：各事务类型的 **实际执行次数 / 错误数**、EWMA 时延（秒）与 TPC-C 建议上限。

| Type | Count | Errors | Mix % | EWMA Latency | TPC-C Limit | Status |
| --- | --- | --- | --- | --- | --- | --- |
| NEW_ORDER | 241,835 | 0 | — | 0.600 | 5s | OK |
| PAYMENT | 236,622 | 0 | — | 0.600 | 5s | OK |
| ORDER_STATUS | 23,062 | 0 | — | 0.600 | 5s | OK |
| STOCK_LEVEL | 23,223 | 0 | — | 1.300 | 20s | OK |
| DELIVERY | 22,709 | 0 | — | 0.400 | 5s | OK |
| DELIVERY_BG | 10,832 | 0 | — | 1877.900 | 85s | BREACH |

## 8. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 8.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 1756.7 | 2841.7 | 1082.7 |
| SELECT ops / s | 1098.7 | 1813.1 | 676.8 |
| INSERT ops / s | 230.5 | 389.9 | 137.8 |
| UPDATE ops / s | 392.2 | 593.3 | 235.9 |
| DELETE ops / s | 35.4 | 61.4 | 19.3 |

![SQL ops / s](./sql_ops.png)

### 8.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位按峰值自动换算。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 174.7 KB/s | 280.7 KB/s | 107.7 KB/s |
| Bytes Out | 76.7 KB/s | 127.4 KB/s | 47.2 KB/s |

![SQL Byte Traffic](./sql_bytes.png)

### 8.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 2190.0 | 3774.5 | 815.0 |

![客户端延迟 SQL Max](./sql_latency.png)

### 8.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 23223 | 0 | 1063.9 | 1.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity...` |
| SELECT | 23062 | 264 | 182.6 | 1.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id D...` |
| UPDATE | 236640 | 1685 | 53.2 | 1.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| UPDATE | 242484 | 1 | 40.3 | 10.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt ...` |
| INSERT | 242482 | 0 | 38.5 | 10.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ...` |
| UPDATE | 238330 | 0 | 37.2 | 1.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| SELECT | 257370 | 0 | 36.2 | 1.0 | `SELECT d_tax, d_next_o_id FROM bmsql_district WHERE d_w_id = ? AND d_id = ? FOR UPDATE` |
| SELECT | 242665 | 14703 | 35.4 | 1.0 | `SELECT c_discount, c_last, c_credit, w_tax FROM bmsql_customer JOIN bmsql_warehouse ON (w_id = c_w_id) WHERE c_w_id =...` |
| SELECT | 149062 | 17 | 25.1 | 1.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| DELETE | 149062 | 0 | 15.8 | 1.0 | `DELETE FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? AND no_o_id = ?` |
| UPDATE | 149049 | 10 | 12.4 | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance + ?, c_delivery_cnt = c_delivery_cnt + 1 WHERE c_w_id = ? AND c_d_id ...` |
| UPDATE | 149062 | 0 | 10.5 | 10.0 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| SELECT | 23062 | 0 | 9.3 | 10.0 | `SELECT ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d FROM bmsql_order_line WHERE ol_w_id = ? AND ol_...` |
| UPDATE | 149062 | 0 | 8.5 | 1.0 | `UPDATE bmsql_oorder SET o_carrier_id = ? WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| SELECT | 149059 | 0 | 7.9 | 1.0 | `SELECT sum(ol_amount) AS sum_ol_amount FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| UPDATE | 24335 | 0 | 7.8 | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt...` |
| UPDATE | 212303 | 0 | 7.5 | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt...` |
| INSERT | 242665 | 0 | 7.1 | 1.0 | `INSERT INTO bmsql_oorder (o_id, o_d_id, o_w_id, o_c_id, o_entry_d, o_ol_cnt, o_all_local) VALUES (?, ?, ?, ?, ?, ?, ?)` |
| UPDATE | 242665 | 0 | 6.9 | 1.0 | `UPDATE bmsql_district SET d_next_o_id = d_next_o_id + 1 WHERE d_w_id = ? AND d_id = ?` |
| SELECT | 236638 | 0 | 6.5 | 1.0 | `SELECT w_name, w_street_1, w_street_2, w_city, w_state, w_zip FROM bmsql_warehouse WHERE w_id = ?` |
| SELECT | 149062 | 0 | 6.0 | 1.0 | `SELECT o_c_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| SELECT | 23329 | 0 | 5.4 | 1.0 | `SELECT c_first, c_middle, c_last, c_balance FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| SELECT | 238328 | 0 | 4.5 | 1.0 | `SELECT d_name, d_street_1, d_street_2, d_city, d_state, d_zip FROM bmsql_district WHERE d_w_id = ? AND d_id = ?` |
| SELECT | 236638 | 0 | 4.4 | 1.0 | `SELECT c_first, c_middle, c_last, c_street_1, c_street_2, c_city, c_state, c_zip, c_phone, c_since, c_credit, c_credi...` |
| SELECT | 156080 | 0 | 4.4 | 3.4 | `SELECT c_id FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_last = ? ORDER BY c_first` |
| INSERT | 242665 | 0 | 3.8 | 1.0 | `INSERT INTO bmsql_new_order (no_o_id, no_d_id, no_w_id) VALUES (?, ?, ?)` |
| SELECT | 24335 | 0 | 3.8 | 1.0 | `SELECT c_data FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| INSERT | 236638 | 0 | 3.7 | 1.0 | `INSERT INTO bmsql_history (h_c_id, h_c_d_id, h_c_w_id, h_d_id, h_w_id, h_date, h_amount, h_data) VALUES (?, ?, ?, ?, ...` |
| SELECT | 2428614 | 0 | 2.6 | 1.0 | `SELECT i_price, i_name, i_data FROM bmsql_item WHERE i_id = ?` |
| SELECT | 240062 | 174 | 2.6 | 1.0 | `SELECT s_quantity, s_data, s_dist_01, s_dist_02, s_dist_03, s_dist_04, s_dist_05, s_dist_06, s_dist_07, s_dist_08, s_...` |

共 30 条归一化语句；上表展示延迟最高的 30 条。

## 9. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-08-26 16:17:30 +0800 | 已创建 | experiment created |
| 2026-08-26 16:17:30 +0800 | 准备中 | driver.prepare() |
| 2026-08-26 16:17:34 +0800 | 准备中 | host metrics collector started on 3 node(s) |
| 2026-08-26 16:17:34 +0800 | 预热 | starting load + governor |
| 2026-08-26 16:18:36 +0800 | 发压运行 | baseline window |
| 2026-08-26 17:16:24 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-08-26 17:16:54 +0800 | 已完成 | experiment completed |

## 10. 附录

- 输入 URL：`http://127.0.0.1:8080`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
