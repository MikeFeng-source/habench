# HABenchmark 压力性能测试报告：tpcc-oceanbase-wh10-stress-1h

- **生成时间**：2026-07-27 11:05:28 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`tpcc-oceanbase-wh10-stress-1h-20260727025216`
- **驱动**：tpcc
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**峰值 TPS 56.5 · 平均 TPS 47.0**
- **说明**：不限速满速发压结果；结论以吞吐指标为准（不做通过/不通过判定）。本实验未启用一致性校验。

> **看图请打开同目录 [`report.html`](report.html)**（浏览器打开）。 Cursor / VS Code 的 Markdown 预览默认禁用 `data:` 图片，外链也常不渲染。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

文件：[`report_tps.png`](./report_tps.png) · 压力测试吞吐曲线。

![tpmC 时序](./report_tpmc.png)

文件：[`report_tpmc.png`](./report_tpmc.png) · TPC-C **tpmC**（= NOPM，New-Order/分钟）。

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | OceanBase |
| 数据库版本 | — |
| 连接策略 | round-robin |
| JDBC URL | `jdbc:mysql://10.110.105.75:2881/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&cachePrepStmts=true&prepStmtCacheSize=256&prepStmtCacheSqlLimit=2048&rewriteBatchedStatements=true&useUnicode=true&characterEncoding=utf-8&connectTimeout=2000&socketTimeout=120000` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 3 |
| 连接地址（主机:端口） | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 |
| 发压并发 | sutThreads=40 |
| 连接分配说明 | 发压并发合计 40，下表按节点均分。 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | db-n1 | root@sys | 10.110.105.75:2881 | 14 |
| 2 | db-n2 | root@sys | 10.110.105.76:2881 | 13 |
| 3 | db-n3 | root@sys | 10.110.105.77:2881 | 13 |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 驱动 / 场景 | tpcc |
| 测试类型 | 压力测试（不限速，测极限吞吐） |
| 限速 | 关闭（无限流 / 满速发压） |
| propertiesFile | ../../generated/compare/tpcc/props.oceanbase.wh10.stress |
| prepareSchema | 是 |
| warehouses | 10 |
| 阶段时长 | load=0s · warmup=120s · run=3450s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 166.83 min（含建表/灌数） |
| 初始化数据量 | **10** 仓（TPC-C warehouses） |
| 是否建表/灌数 | prepareSchema=true |

## 3. 数据库节点硬件配置

未提供硬件信息。可用 `--meta` 指定，或加 `--collect-hw` 经 SSH 采集（需 YAML 中的 sshUser/sshPort/节点）。

## 4. 性能结果

压力测试关注满速发压下的吞吐与错误；**不以「稳态 TPS 基线」或 RTO/RPO 作为本报告核心指标**。 TPC-C 场景另报 **tpmC（= NOPM，New-Order/分钟）**。

| 指标 | 值 |
| --- | --- |
| 平均 TPS（窗口） | 47.0 |
| 峰值 TPS（窗口 max） | 56.5 |
| 最低 TPS（窗口 min） | 35.8 |
| 采样点数 | 700 |
| 平均 tpmC（窗口） | 1208.2 |
| 峰值 tpmC（窗口 max） | 1374.0 |
| 最低 tpmC（窗口 min） | 1050.0 |
| 全程 Overall tpmC | 78.0 |

## 5. Transaction Latency (seconds, EWMA)

与 Console「TPC-C」页同名表一致：各事务类型的 **实际执行次数 / 错误数**、EWMA 时延（秒）与 TPC-C 建议上限。

| Type | Count | Errors | Mix % | EWMA Latency | TPC-C Limit | Status |
| --- | --- | --- | --- | --- | --- | --- |
| NEW_ORDER | 70,522 | 0 | 44.507 | 2.705（mean） | 5s | OK |
| PAYMENT | 67,899 | 0 | 42.851 | 1.909（mean） | 5s | OK |
| ORDER_STATUS | 6,645 | 0 | 4.194 | 1.563（mean） | 5s | OK |
| STOCK_LEVEL | 6,785 | 0 | 4.282 | 1.482（mean） | 20s | OK |
| DELIVERY | 6,601 | 0 | 4.166 | 1.413（mean） | 5s | OK |
| DELIVERY_BG | 5,903 | 0 | 0.000 | 194.502（mean） | 85s | BREACH |

## 6. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 6.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 544.4 | 683.4 | 334.2 |
| SELECT ops / s | 334.7 | 424.5 | 205.7 |
| INSERT ops / s | 68.1 | 89.3 | 42.7 |
| UPDATE ops / s | 127.1 | 164.9 | 76.8 |
| DELETE ops / s | 14.4 | 17.8 | 9.0 |

![SQL ops / s](./sql_ops.png)

### 6.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位 B/s。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 54.0 KB/s | 68.4 KB/s | 32.9 KB/s |
| Bytes Out | 21.4 KB/s | 27.2 KB/s | 13.0 KB/s |

![SQL Byte Traffic](./sql_bytes.png)

### 6.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 1912.6 | 4806.5 | 697.7 |

![客户端延迟 SQL Max](./sql_latency.png)

### 6.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| UPDATE | 68403 | 0 | 198.4 | 1.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| SELECT | 71062 | 1 | 196.0 | 1.0 | `SELECT d_tax, d_next_o_id FROM bmsql_district WHERE d_w_id = ? AND d_id = ? FOR UPDATE` |
| UPDATE | 71042 | 0 | 182.0 | 10.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt ...` |
| INSERT | 71039 | 0 | 92.6 | 0.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ...` |
| UPDATE | 68401 | 0 | 79.8 | 1.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| SELECT | 6842 | 0 | 36.9 | 1.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity...` |
| SELECT | 59353 | 0 | 35.2 | 1.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| SELECT | 6697 | 0 | 34.4 | 1.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id D...` |
| UPDATE | 59350 | 0 | 32.8 | 10.0 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| SELECT | 70369 | 0 | 32.8 | 1.0 | `SELECT s_quantity, s_data, s_dist_01, s_dist_02, s_dist_03, s_dist_04, s_dist_05, s_dist_06, s_dist_07, s_dist_08, s_...` |
| SELECT | 68401 | 0 | 32.6 | 1.0 | `SELECT c_first, c_middle, c_last, c_street_1, c_street_2, c_city, c_state, c_zip, c_phone, c_since, c_credit, c_credi...` |
| SELECT | 6697 | 0 | 32.6 | 10.0 | `SELECT ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d FROM bmsql_order_line WHERE ol_w_id = ? AND ol_...` |
| SELECT | 71062 | 0 | 32.3 | 1.0 | `SELECT c_discount, c_last, c_credit, w_tax FROM bmsql_customer JOIN bmsql_warehouse ON (w_id = c_w_id) WHERE c_w_id =...` |
| DELETE | 59353 | 0 | 32.2 | 1.0 | `DELETE FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? AND no_o_id = ?` |
| UPDATE | 6713 | 0 | 32.2 | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt...` |
| UPDATE | 59352 | 0 | 32.2 | 1.0 | `UPDATE bmsql_oorder SET o_carrier_id = ? WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| SELECT | 68403 | 0 | 32.1 | 1.0 | `SELECT d_name, d_street_1, d_street_2, d_city, d_state, d_zip FROM bmsql_district WHERE d_w_id = ? AND d_id = ?` |
| SELECT | 68401 | 0 | 32.1 | 1.0 | `SELECT w_name, w_street_1, w_street_2, w_city, w_state, w_zip FROM bmsql_warehouse WHERE w_id = ?` |
| UPDATE | 59350 | 0 | 32.1 | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance + ?, c_delivery_cnt = c_delivery_cnt + 1 WHERE c_w_id = ? AND c_d_id ...` |
| SELECT | 6697 | 0 | 32.1 | 1.0 | `SELECT c_first, c_middle, c_last, c_balance FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| UPDATE | 61687 | 0 | 32.0 | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt...` |
| SELECT | 59350 | 0 | 32.0 | 1.0 | `SELECT sum(ol_amount) AS sum_ol_amount FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| SELECT | 710202 | 0 | 31.9 | 1.0 | `SELECT i_price, i_name, i_data FROM bmsql_item WHERE i_id = ?` |
| UPDATE | 71062 | 0 | 31.9 | 1.0 | `UPDATE bmsql_district SET d_next_o_id = d_next_o_id + 1 WHERE d_w_id = ? AND d_id = ?` |
| SELECT | 6713 | 0 | 31.9 | 1.0 | `SELECT c_data FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| SELECT | 59352 | 0 | 31.8 | 1.0 | `SELECT o_c_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| SELECT | 44991 | 0 | 31.8 | 1.9 | `SELECT c_id FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_last = ? ORDER BY c_first` |
| INSERT | 71061 | 0 | 30.7 | 1.0 | `INSERT INTO bmsql_oorder (o_id, o_d_id, o_w_id, o_c_id, o_entry_d, o_ol_cnt, o_all_local) VALUES (?, ?, ?, ?, ?, ?, ?)` |
| INSERT | 68400 | 0 | 30.6 | 1.0 | `INSERT INTO bmsql_history (h_c_id, h_c_d_id, h_c_w_id, h_d_id, h_w_id, h_date, h_amount, h_data) VALUES (?, ?, ?, ?, ...` |
| INSERT | 71060 | 0 | 30.5 | 1.0 | `INSERT INTO bmsql_new_order (no_o_id, no_d_id, no_w_id) VALUES (?, ?, ?)` |

共 30 条归一化语句；上表展示延迟最高的 30 条。

## 7. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-07-27 02:52:16 +0800 | 已创建 | experiment created |
| 2026-07-27 02:52:16 +0800 | 准备中 | driver.prepare() |
| 2026-07-27 05:39:06 +0800 | 预热 | starting load + governor |
| 2026-07-27 05:40:08 +0800 | 发压运行 | baseline window |
| 2026-07-27 06:37:56 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-07-27 06:38:26 +0800 | 已完成 | experiment completed |

## 8. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
