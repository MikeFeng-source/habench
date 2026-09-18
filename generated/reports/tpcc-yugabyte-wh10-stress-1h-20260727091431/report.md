# HABenchmark 压力性能测试报告：tpcc-yugabyte-wh10-stress-1h

- **生成时间**：2026-07-27 11:42:37 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`tpcc-yugabyte-wh10-stress-1h-20260727091431`
- **驱动**：tpcc
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**峰值 TPS 65.7 · 平均 TPS 57.7**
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
| 数据库名称 | YugabyteDB |
| 数据库版本 | — |
| 连接策略 | multi-host |
| JDBC URL | `jdbc:postgresql://10.110.105.75:5433,10.110.105.76:5433,10.110.105.77:5433/yugabyte?sslmode=disable&loadBalanceHosts=true&targetServerType=any&connectTimeout=2&loginTimeout=2&socketTimeout=30` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 3 |
| 连接地址（主机:端口） | 10.110.105.75:5433, 10.110.105.76:5433, 10.110.105.77:5433 |
| 发压并发 | sutThreads=40 |
| 连接分配说明 | multi-host 负载均衡；发压并发合计 40，下表按节点均分（≈）。 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | cluster-n1 | yugabyte | 10.110.105.75:5433 | ≈14 |
| 2 | cluster-n2 | yugabyte | 10.110.105.76:5433 | ≈13 |
| 3 | cluster-n3 | yugabyte | 10.110.105.77:5433 | ≈13 |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 驱动 / 场景 | tpcc |
| 测试类型 | 压力测试（不限速，测极限吞吐） |
| 限速 | 关闭（无限流 / 满速发压） |
| propertiesFile | ../../generated/compare/tpcc/props.yugabyte.wh10.stress |
| prepareSchema | 是 |
| warehouses | 10 |
| 阶段时长 | load=0s · warmup=120s · run=3450s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 82.99 min（含建表/灌数） |
| 初始化数据量 | **10** 仓（TPC-C warehouses） |
| 是否建表/灌数 | prepareSchema=true |

## 3. 数据库节点硬件配置

未提供硬件信息。可用 `--meta` 指定，或加 `--collect-hw` 经 SSH 采集（需 YAML 中的 sshUser/sshPort/节点）。

## 4. 性能结果

压力测试关注满速发压下的吞吐与错误；**不以「稳态 TPS 基线」或 RTO/RPO 作为本报告核心指标**。 TPC-C 场景另报 **tpmC（= NOPM，New-Order/分钟）**。

| 指标 | 值 |
| --- | --- |
| 平均 TPS（窗口） | 57.7 |
| 峰值 TPS（窗口 max） | 65.7 |
| 最低 TPS（窗口 min） | 46.2 |
| 采样点数 | 700 |
| 平均 tpmC（窗口） | 1488.9 |
| 峰值 tpmC（窗口 max） | 1656.0 |
| 最低 tpmC（窗口 min） | 1278.0 |
| 全程 Overall tpmC | 61.0 |

## 5. Transaction Latency (seconds, EWMA)

与 Console「TPC-C」页同名表一致：各事务类型的 **实际执行次数 / 错误数**、EWMA 时延（秒）与 TPC-C 建议上限。

| Type | Count | Errors | Mix % | EWMA Latency | TPC-C Limit | Status |
| --- | --- | --- | --- | --- | --- | --- |
| NEW_ORDER | 87,237 | 0 | 44.382 | 2.170（mean） | 5s | OK |
| PAYMENT | 84,722 | 0 | 43.103 | 1.561（mean） | 5s | OK |
| ORDER_STATUS | 8,233 | 0 | 4.189 | 1.296（mean） | 5s | OK |
| STOCK_LEVEL | 8,081 | 0 | 4.111 | 1.216（mean） | 20s | OK |
| DELIVERY | 8,285 | 0 | 4.215 | 1.145（mean） | 5s | OK |
| DELIVERY_BG | 6,133 | 0 | 0.000 | 466.333（mean） | 85s | BREACH |

## 6. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 6.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 652.7 | 816.0 | 443.5 |
| SELECT ops / s | 405.0 | 511.0 | 273.0 |
| INSERT ops / s | 84.1 | 111.4 | 55.5 |
| UPDATE ops / s | 148.7 | 191.9 | 97.8 |
| DELETE ops / s | 14.9 | 18.2 | 10.5 |

![SQL ops / s](./sql_ops.png)

### 6.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位 B/s。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 64.9 KB/s | 81.6 KB/s | 43.2 KB/s |
| Bytes Out | 27.7 KB/s | 34.8 KB/s | 19.1 KB/s |

![SQL Byte Traffic](./sql_bytes.png)

### 6.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 1316.8 | 4856.0 | 603.3 |

![客户端延迟 SQL Max](./sql_latency.png)

### 6.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 87581 | 0 | 160.8 | 1.0 | `SELECT d_tax, d_next_o_id FROM bmsql_district WHERE d_w_id = ? AND d_id = ? FOR UPDATE` |
| UPDATE | 85019 | 0 | 132.0 | 1.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| UPDATE | 85016 | 0 | 74.7 | 1.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| SELECT | 8133 | 0 | 40.5 | 1.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity...` |
| UPDATE | 87556 | 0 | 40.5 | 10.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt ...` |
| SELECT | 8266 | 0 | 39.7 | 1.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id D...` |
| INSERT | 87556 | 0 | 38.4 | 10.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ...` |
| SELECT | 61600 | 0 | 36.0 | 1.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| UPDATE | 61597 | 0 | 31.7 | 10.0 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| UPDATE | 8536 | 0 | 31.4 | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt...` |
| SELECT | 86655 | 0 | 31.3 | 1.0 | `SELECT s_quantity, s_data, s_dist_01, s_dist_02, s_dist_03, s_dist_04, s_dist_05, s_dist_06, s_dist_07, s_dist_08, s_...` |
| SELECT | 85014 | 0 | 31.2 | 1.0 | `SELECT c_first, c_middle, c_last, c_street_1, c_street_2, c_city, c_state, c_zip, c_phone, c_since, c_credit, c_credi...` |
| UPDATE | 76478 | 0 | 31.1 | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt...` |
| UPDATE | 61598 | 0 | 31.1 | 1.0 | `UPDATE bmsql_oorder SET o_carrier_id = ? WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| UPDATE | 61597 | 0 | 31.0 | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance + ?, c_delivery_cnt = c_delivery_cnt + 1 WHERE c_w_id = ? AND c_d_id ...` |
| SELECT | 56163 | 0 | 30.9 | 2.3 | `SELECT c_id FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_last = ? ORDER BY c_first` |
| UPDATE | 87580 | 0 | 30.9 | 1.0 | `UPDATE bmsql_district SET d_next_o_id = d_next_o_id + 1 WHERE d_w_id = ? AND d_id = ?` |
| DELETE | 61598 | 0 | 30.8 | 1.0 | `DELETE FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? AND no_o_id = ?` |
| SELECT | 87581 | 0 | 30.8 | 1.0 | `SELECT c_discount, c_last, c_credit, w_tax FROM bmsql_customer JOIN bmsql_warehouse ON (w_id = c_w_id) WHERE c_w_id =...` |
| INSERT | 87579 | 0 | 30.8 | 1.0 | `INSERT INTO bmsql_oorder (o_id, o_d_id, o_w_id, o_c_id, o_entry_d, o_ol_cnt, o_all_local) VALUES (?, ?, ?, ?, ?, ?, ?)` |
| SELECT | 8266 | 0 | 30.8 | 10.0 | `SELECT ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d FROM bmsql_order_line WHERE ol_w_id = ? AND ol_...` |
| INSERT | 85013 | 0 | 30.7 | 1.0 | `INSERT INTO bmsql_history (h_c_id, h_c_d_id, h_c_w_id, h_d_id, h_w_id, h_date, h_amount, h_data) VALUES (?, ?, ?, ?, ...` |
| INSERT | 87576 | 0 | 30.5 | 1.0 | `INSERT INTO bmsql_new_order (no_o_id, no_d_id, no_w_id) VALUES (?, ?, ?)` |
| SELECT | 8536 | 0 | 30.5 | 1.0 | `SELECT c_data FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| SELECT | 85017 | 0 | 30.4 | 1.0 | `SELECT d_name, d_street_1, d_street_2, d_city, d_state, d_zip FROM bmsql_district WHERE d_w_id = ? AND d_id = ?` |
| SELECT | 85016 | 0 | 30.3 | 1.0 | `SELECT w_name, w_street_1, w_street_2, w_city, w_state, w_zip FROM bmsql_warehouse WHERE w_id = ?` |
| SELECT | 61597 | 0 | 30.3 | 1.0 | `SELECT sum(ol_amount) AS sum_ol_amount FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| SELECT | 8266 | 0 | 30.3 | 1.0 | `SELECT c_first, c_middle, c_last, c_balance FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| SELECT | 875303 | 0 | 30.2 | 1.0 | `SELECT i_price, i_name, i_data FROM bmsql_item WHERE i_id = ?` |
| SELECT | 61598 | 0 | 30.1 | 1.0 | `SELECT o_c_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |

共 30 条归一化语句；上表展示延迟最高的 30 条。

## 7. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-07-27 09:14:31 +0800 | 已创建 | experiment created |
| 2026-07-27 09:14:31 +0800 | 准备中 | driver.prepare() |
| 2026-07-27 10:37:31 +0800 | 预热 | starting load + governor |
| 2026-07-27 10:38:33 +0800 | 发压运行 | baseline window |
| 2026-07-27 11:36:21 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-07-27 11:36:51 +0800 | 已完成 | experiment completed |

## 8. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
