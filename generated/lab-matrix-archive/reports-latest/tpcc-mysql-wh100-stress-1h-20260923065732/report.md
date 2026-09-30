# Habench 压力性能测试报告：tpcc-mysql-wh100-stress-1h

- **测试时间**：2026-09-23 06:59:32 +0800 ~ 2026-09-23 07:57:02 +0800
- **生成时间**：2026-09-29 15:10:53 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`tpcc-mysql-wh100-stress-1h-20260923065732`
- **压测场景**：TPC-C · 压力 · wh=100
- **run_id**：`tpcc-mysql-wh100-stress-1h-20260923065732`
- **source_ref**：`/home/blackhole/project/go/src/github.com/habench/generated/compare/tpcc/tpcc-mysql-wh100-stress-1h.yaml`
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过（峰值 TPS 980.5，平均 TPS 854.7）**
- **说明**：不限速满速发压；结论须写明 TPS。本实验未启用一致性校验。

## 测试场景说明

本报告为 **TPC-C 类订单混合负载压力测试**（场景：TPC-C · 压力 · wh=100）。在 warehouses=100 规模下不限速满速发压，主要观察 **仅成功事务吞吐（TPS）与 New-Order tpmC**，并统计失败事务数/失败率；非 TPC 官方审计成绩。

| 项 | 值 |
| --- | --- |
| 测试是什么 | 压力测试（不限速，测极限吞吐） |
| 场景标签 | TPC-C · 压力 · wh=100 |
| 主要看什么 | 仅成功 TPS（及 TPC-C 时的仅成功 tpmC）；附失败数/失败率 |
| 测试时间 | 2026-09-23 06:59:32 +0800 ~ 2026-09-23 07:57:02 +0800 |
| 限速 | 关闭（满速） |
| 规模 / 时长 | sutThreads=80 · warehouses=100 · warmup=120s · run=3450s |
| 故障注入 | 无 |
| 报告模板 | 压力测试（stress） |

> 详细发压参数见下文「2.2 测试场景与发压配置」。**测试时间**为实验实际起止，不是报告生成时间。

## 1. 发压时序图

未生成时序图（无 TPS 数据或 matplotlib 不可用）。

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | MySQL |
| 数据库版本 | 8.0.41 |
| 连接策略 | failover |
| JDBC / 连接 URL | `jdbc:mysql://10.110.105.75:3306/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&cachePrepStmts=true&prepStmtCacheSize=256&prepStmtCacheSqlLimit=2048&rewriteBatchedStatements=true&connectTimeout=2000&socketTimeout=120000` |
| JDBC 驱动（Maven） | `mysql:mysql-connector-java:8.0.23` |
| JDBC 驱动类 | `com.mysql.cj.jdbc.Driver` |
| 协议 | jdbc:mysql |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 1 |
| 连接地址（主机:端口） | 10.110.105.75:3306 |
| 发压并发 | sutThreads=80 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | db-n1 | root | 10.110.105.75:3306 | 80 |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 压测场景 | TPC-C · 压力 · wh=100 |
| 测试类型 | 压力测试（不限速，测极限吞吐） |
| 限速 | 关闭（无限流 / 满速发压） |
| propertiesFile | ../../generated/compare/tpcc/props.mysql.wh100.stress |
| prepareSchema | 是 |
| warehouses | 100 |
| 发压并发 | sutThreads=80=80 |
| 阶段时长 | load=0s · warmup=120s · run=3450s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | — |
| 初始化数据量 | **100** 仓（TPC-C warehouses） |
| 是否建表/灌数 | prepareSchema=true |

## 3. 数据库节点硬件配置

未采集节点硬件信息。

## 4. 主机资源使用（压测过程）

无主机资源时序（未开启 `collectHostMetrics` 或取回失败）。

## 5. 数据目录占用

无目录占用数据（未开启 `collectHostMetrics` 或取回失败）。

## 6. 性能结果

| 指标 | 值 |
| --- | --- |
| 平均 TPS（窗口 · 驱动计数，含失败） | 854.7 |
| 峰值 TPS（窗口 max · 含失败） | 980.5 |
| 最低 TPS（窗口 min · 含失败） | 854.7 |
| 采样点数 | 1 |

## 7. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

> **无发压端 SQL 时序**：依赖 Console `/api/ts/query`（`driver.sql.*`）或同目录 `driver_sql.json` sidecar。常见原因：① 实验时未启动 UI（`runUIServer.sh`）；② `HABENCH_UI_INGEST=0` 关闭了推送；③ 离线 `--from-json` 重生成且无 sidecar。TPS 可从 `benchmark.log` 回填，但 SQL ops / 流量 / 延迟没有日志回退源。

### 7.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

（见上方说明）

### 7.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位按峰值自动换算。

（见上方说明）

### 7.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

（见上方说明）

### 7.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 124204 | 0 | 0.0 | 0.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity...` |
| — | 124667 | 0 | 0.0 | 0.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id D...` |
| — | 842341 | 0 | 0.0 | 0.0 | `SELECT c_id FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_last = ? ORDER BY c_first` |
| — | 248329 | 0 | 0.0 | 0.0 | `UPDATE bmsql_customer SET c_balance = c_balance + ?, c_delivery_cnt = c_delivery_cnt + 1 WHERE c_w_id = ? AND c_d_id ...` |
| — | 248329 | 0 | 0.0 | 0.0 | `UPDATE bmsql_oorder SET o_carrier_id = ? WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| — | 248329 | 0 | 0.0 | 0.0 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| — | 127997 | 0 | 0.0 | 0.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt...` |
| — | 1152227 | 0 | 0.0 | 0.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt...` |
| — | 1280224 | 0 | 0.0 | 0.0 | `INSERT INTO bmsql_history (h_c_id, h_c_d_id, h_c_w_id, h_d_id, h_w_id, h_date, h_amount, h_data) VALUES (?, ?, ?, ?, ...` |
| — | 248332 | 0 | 0.0 | 0.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| — | 1280242 | 0 | 0.0 | 0.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| — | 1309673 | 0 | 0.0 | 0.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ...` |
| — | 1309691 | 0 | 0.0 | 0.0 | `INSERT INTO bmsql_oorder (o_id, o_d_id, o_w_id, o_c_id, o_entry_d, o_ol_cnt, o_all_local) VALUES (?, ?, ?, ?, ?, ?, ?)` |
| — | 124667 | 0 | 0.0 | 0.0 | `SELECT ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d FROM bmsql_order_line WHERE ol_w_id = ? AND ol_...` |
| — | 1309674 | 0 | 0.0 | 0.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt ...` |

共 15 条归一化语句；上表展示延迟最高的 15 条。

## 8. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-09-23 06:57:32 +0800 | 已创建 | offline rewrite |
| 2026-09-23 06:59:32 +0800 | 发压运行 | steady |
| 2026-09-23 07:57:02 +0800 | 已完成 | completed |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`

---

*由 habench-ha-report / generate_ha_report.py 自动生成。*
