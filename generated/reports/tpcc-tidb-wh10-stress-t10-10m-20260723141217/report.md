# HABenchmark 压力性能测试报告：tpcc-tidb-wh10-stress-t10-10m

- **生成时间**：2026-07-23 14:22:35 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`tpcc-tidb-wh10-stress-t10-10m-20260723141217`
- **驱动**：tpcc
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**峰值 TPS 2.2 · 平均 TPS 0.9**
- **说明**：不限速满速发压结果；结论以吞吐指标为准（不做通过/不通过判定）。本实验未启用一致性校验。

> **看图请打开同目录 [`report.html`](report.html)**（浏览器打开）。 Cursor / VS Code 的 Markdown 预览默认禁用 `data:` 图片，外链也常不渲染。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

文件：[`report_tps.png`](./report_tps.png) · 压力测试吞吐曲线。

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | TiDB |
| 数据库版本 | — |
| 连接策略 | round-robin |
| JDBC URL | `jdbc:mysql://10.110.105.75:4000/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&tcpKeepAlive=true&connectTimeout=2000&socketTimeout=120000` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 端点数 | 3 |
| 连接地址（主机:端口） | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 |
| 发压并发 | — |

| # | 名称 | 角色 | 用户 | 主机:端口 | JDBC URL |
| --- | --- | --- | --- | --- | --- |
| 1 | db-n1 | primary | root | 10.110.105.75:4000 | `jdbc:mysql://10.110.105.75:4000/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&tcpKeepAlive=true&connectTimeout=2000&socketTimeout=120000` |
| 2 | db-n2 | replica | root | 10.110.105.76:4000 | `jdbc:mysql://10.110.105.76:4000/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&tcpKeepAlive=true&connectTimeout=2000&socketTimeout=120000` |
| 3 | db-n3 | replica | root | 10.110.105.77:4000 | `jdbc:mysql://10.110.105.77:4000/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&tcpKeepAlive=true&connectTimeout=2000&socketTimeout=120000` |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 驱动 / 场景 | tpcc |
| 测试类型 | 压力测试（不限速，测极限吞吐） |
| 限速 | 关闭（无限流 / 满速发压） |
| propertiesFile | ../../generated/compare/tpcc/props.tidb.wh10.stress.t10 |
| prepareSchema | 否 |
| warehouses | 10 |
| 阶段时长 | load=0s · warmup=60s · run=510s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| 初始化时长（PREPARING） | 3 ms |
| 初始化数据量 | **10** 仓（TPC-C warehouses） |
| 是否建表/灌数 | 否 / 跳过（已有数据） |

## 3. 数据库节点硬件配置

未提供硬件信息。可用 `--meta` 指定，或加 `--collect-hw` 经 SSH 采集（需 YAML 中的 sshUser/sshPort/节点）。

## 4. 性能结果

压力测试关注满速发压下的吞吐与错误；**不以「稳态 TPS 基线」或 RTO/RPO 作为本报告核心指标**。 TPC-C 场景另报 **tpmC（= NOPM，New-Order/分钟）**。

| 指标 | 值 |
| --- | --- |
| 平均 TPS（窗口） | 0.9 |
| 峰值 TPS（窗口 max） | 2.2 |
| 最低 TPS（窗口 min） | 0.3 |
| 采样点数 | 124 |
| 平均 tpmC / NOPM（窗口） | 22.9 |
| 峰值 tpmC / NOPM（窗口 max） | 72.0 |
| 最低 tpmC / NOPM（窗口 min） | 6.0 |
| 驱动 Total Ops | 0 |
| 驱动 Total errors | 0 |

## 5. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 5.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 7.7 | 17.8 | 1.3 |
| SELECT ops / s | 4.8 | 9.8 | 0.5 |
| INSERT ops / s | 1.1 | 3.3 | 0.2 |
| UPDATE ops / s | 1.8 | 5.3 | 0.2 |
| DELETE ops / s | 0.3 | 0.7 | 0.1 |

![SQL ops / s](./sql_ops.png)

### 5.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位 B/s。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 758 B/s | 1.9 KB/s | 132 B/s |
| Bytes Out | 307 B/s | 785 B/s | 11 B/s |

![SQL Byte Traffic](./sql_bytes.png)

### 5.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 5629.4 | 17144.5 | 204.0 |

![客户端延迟 SQL Max](./sql_latency.png)

### 5.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| UPDATE | 178 | 0 | 10250.3 | 10.2 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt ...` |
| UPDATE | 146 | 0 | 2876.4 | 10.4 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| SELECT | 12 | 0 | 2849.8 | 1.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity...` |
| UPDATE | 156 | 0 | 2776.6 | 1.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| SELECT | 17 | 0 | 2746.2 | 10.9 | `SELECT ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d FROM bmsql_order_line WHERE ol_w_id = ? AND ol_...` |
| SELECT | 145 | 0 | 2256.4 | 1.0 | `SELECT sum(ol_amount) AS sum_ol_amount FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| SELECT | 187 | 0 | 1570.1 | 1.0 | `SELECT d_tax, d_next_o_id FROM bmsql_district WHERE d_w_id = ? AND d_id = ? FOR UPDATE` |
| SELECT | 181 | 0 | 966.2 | 1.0 | `SELECT s_quantity, s_data, s_dist_01, s_dist_02, s_dist_03, s_dist_04, s_dist_05, s_dist_06, s_dist_07, s_dist_08, s_...` |
| UPDATE | 14 | 0 | 600.7 | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt...` |
| UPDATE | 145 | 0 | 587.8 | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance + ?, c_delivery_cnt = c_delivery_cnt + 1 WHERE c_w_id = ? AND c_d_id ...` |
| UPDATE | 142 | 0 | 587.5 | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt...` |
| SELECT | 156 | 0 | 533.8 | 1.0 | `SELECT c_first, c_middle, c_last, c_street_1, c_street_2, c_city, c_state, c_zip, c_phone, c_since, c_credit, c_credi...` |
| SELECT | 17 | 0 | 492.6 | 1.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id D...` |
| SELECT | 17 | 0 | 446.6 | 1.0 | `SELECT c_first, c_middle, c_last, c_balance FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| SELECT | 14 | 0 | 416.0 | 1.0 | `SELECT c_data FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| SELECT | 187 | 0 | 415.8 | 1.0 | `SELECT c_discount, c_last, c_credit, w_tax FROM bmsql_customer JOIN bmsql_warehouse ON (w_id = c_w_id) WHERE c_w_id =...` |
| SELECT | 92 | 0 | 403.2 | 2.0 | `SELECT c_id FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_last = ? ORDER BY c_first` |
| UPDATE | 146 | 0 | 277.7 | 1.0 | `UPDATE bmsql_oorder SET o_carrier_id = ? WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| SELECT | 146 | 0 | 242.5 | 1.0 | `SELECT o_c_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| SELECT | 146 | 0 | 101.9 | 1.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| DELETE | 146 | 0 | 87.3 | 1.0 | `DELETE FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? AND no_o_id = ?` |
| SELECT | 1880 | 0 | 81.7 | 1.0 | `SELECT i_price, i_name, i_data FROM bmsql_item WHERE i_id = ?` |
| UPDATE | 156 | 0 | 46.2 | 1.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| INSERT | 178 | 0 | 35.0 | 0.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ...` |
| UPDATE | 187 | 0 | 13.3 | 1.0 | `UPDATE bmsql_district SET d_next_o_id = d_next_o_id + 1 WHERE d_w_id = ? AND d_id = ?` |
| SELECT | 156 | 0 | 12.8 | 1.0 | `SELECT d_name, d_street_1, d_street_2, d_city, d_state, d_zip FROM bmsql_district WHERE d_w_id = ? AND d_id = ?` |
| INSERT | 187 | 0 | 11.7 | 1.0 | `INSERT INTO bmsql_oorder (o_id, o_d_id, o_w_id, o_c_id, o_entry_d, o_ol_cnt, o_all_local) VALUES (?, ?, ?, ?, ?, ?, ?)` |
| SELECT | 156 | 0 | 11.0 | 1.0 | `SELECT w_name, w_street_1, w_street_2, w_city, w_state, w_zip FROM bmsql_warehouse WHERE w_id = ?` |
| INSERT | 156 | 0 | 10.9 | 1.0 | `INSERT INTO bmsql_history (h_c_id, h_c_d_id, h_c_w_id, h_d_id, h_w_id, h_date, h_amount, h_data) VALUES (?, ?, ?, ?, ...` |
| INSERT | 187 | 0 | 10.5 | 1.0 | `INSERT INTO bmsql_new_order (no_o_id, no_d_id, no_w_id) VALUES (?, ?, ?)` |

共 30 条归一化语句；上表展示延迟最高的 30 条。

## 6. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-07-23 14:12:17 +0800 | 已创建 | experiment created |
| 2026-07-23 14:12:17 +0800 | 准备中 | driver.prepare() |
| 2026-07-23 14:12:17 +0800 | 预热 | starting load + governor |
| 2026-07-23 14:13:17 +0800 | 发压运行 | baseline window |
| 2026-07-23 14:22:35 +0800 | 已完成 | experiment completed |

## 7. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`
- UI build：`0.1.0-SNAPSHOT built 2026-07-23T04:39:14Z`
- standalone_ui：`True`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
