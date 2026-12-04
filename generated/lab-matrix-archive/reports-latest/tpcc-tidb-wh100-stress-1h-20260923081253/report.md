# Habench 压力性能测试报告：tpcc-tidb-wh100-stress-1h

- **生成时间**：2026-09-23 17:49:20 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`tpcc-tidb-wh100-stress-1h-20260923081253`
- **压测场景**：TPC-C · 压力 · wh=100
- **run_id**：`tpcc-tidb-wh100-stress-1h-20260923081253`
- **source_ref**：`/data/fyx/habench/generated/compare/tpcc/tpcc-tidb-wh100-stress-1h.yaml`
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过（峰值 TPS 1534.9，平均 TPS 1534.9，tpmC 40398）**
- **说明**：不限速满速发压；结论须写明 TPS。本实验未启用一致性校验。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

![tpmC 时序](./report_tpmc.png)

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | TiDB |
| 数据库版本 | TiDB-v8.5.0 |
| 连接策略 | round-robin |
| JDBC URL | `jdbc:mysql://10.110.105.75:4000/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&cachePrepStmts=true&prepStmtCacheSize=256&prepStmtCacheSqlLimit=2048&rewriteBatchedStatements=true&tcpKeepAlive=true&connectTimeout=2000&socketTimeout=120000` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 3 |
| 连接地址（主机:端口） | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 |
| 发压并发 | sutThreads=80 |
| 连接分配说明 | 发压并发合计 80，下表按节点均分。 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | db-n1 | root | 10.110.105.75:4000 | 27 |
| 2 | db-n2 | root | 10.110.105.76:4000 | 27 |
| 3 | db-n3 | root | 10.110.105.77:4000 | 26 |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 压测场景 | TPC-C · 压力 · wh=100 |
| 测试类型 | 压力测试（不限速，测极限吞吐） |
| 限速 | 关闭（无限流 / 满速发压） |
| propertiesFile | ../../generated/compare/tpcc/props.tidb.wh100.stress |
| prepareSchema | 是 |
| warehouses | 100 |
| 阶段时长 | load=0s · warmup=120s · run=3450s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 25.60 min（含建表/灌数） |
| 初始化数据量 | **100** 仓（TPC-C warehouses） |
| 是否建表/灌数 | prepareSchema=true |

## 3. 数据库节点硬件配置

| 主机 | CPU | 内存 | 磁盘 | 内核 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 142Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST; | Linux 6.8.0-86-generic x86_64 |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 233Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4000NM000A-2HZ; sdd 447.1G rota=0 LOGICAL; | Linux 6.8.0-107-generic x86_64 |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 195Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGICAL; | Linux 6.8.0-100-generic x86_64 |

<details><summary>采集原文</summary>

**10.110.105.75**

```
CPU_COUNT=96
MODEL=Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz
MEM=755Gi total / 142Gi used
DISK=sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST;
UNAME=Linux 6.8.0-86-generic x86_64
```

**10.110.105.76**

```
CPU_COUNT=96
MODEL=Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz
MEM=755Gi total / 233Gi used
DISK=sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4000NM000A-2HZ; sdd 447.1G rota=0 LOGICAL;
UNAME=Linux 6.8.0-107-generic x86_64
```

**10.110.105.77**

```
CPU_COUNT=64
MODEL=Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz
MEM=754Gi total / 195Gi used
DISK=sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGICAL;
UNAME=Linux 6.8.0-100-generic x86_64
```

</details>

## 4. 主机资源使用（压测过程）

![CPU](./host_cpu.png)

![Memory](./host_mem.png)

![Disk IO](./host_disk_io.png)

| 主机 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- |
| server75 | 23.1 / 25.3 | 18.7 / 19.3 | 3.99 KB/s · peak 4.39 KB/s | 66.42 MB/s · peak 97.50 MB/s |
| server76 | 30.5 / 37.5 | 24.5 / 30.9 | 4.00 KB/s · peak 4.39 KB/s | 61.44 MB/s · peak 98.49 MB/s |
| worker77 | 32.2 / 37.2 | 19.8 / 25.9 | 4.00 KB/s · peak 4.39 KB/s | 59.74 MB/s · peak 95.26 MB/s |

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
| 平均 TPS（窗口 · 驱动计数，含失败） | 1512.8 |
| 峰值 TPS（窗口 max · 含失败） | 1677.5 |
| 最低 TPS（窗口 min · 含失败） | 1366.8 |
| 采样点数 | 699 |
| **平均 TPS（窗口 · 仅成功）** | 1534.9 |
| **平均 tpmC（窗口 · 仅成功 New-Order）** | 40398.1 |
| 失败事务数（全程驱动） | 11533 |
| 失败率（全程驱动） | 0.22% |
| 成功事务数（全程 post_success） | 5295477 |
| 驱动 Total Ops | 5307010 |
| 驱动末次 TPS（快照） | 1488.3 |

## 7. Transaction Latency (seconds, EWMA)

与 Console「TPC-C」页同名表一致：各事务类型的 **实际执行次数 / 错误数**、EWMA 时延（秒）与 TPC-C 建议上限。

| Type | Count | Errors | Mix % | EWMA Latency | TPC-C Limit | Status |
| --- | --- | --- | --- | --- | --- | --- |
| NEW_ORDER | 2,327,947 | 0 | — | 0.700 | 5s | OK |
| PAYMENT | 2,275,242 | 0 | — | 0.600 | 5s | OK |
| ORDER_STATUS | 220,904 | 0 | — | 0.700 | 5s | OK |
| STOCK_LEVEL | 222,027 | 0 | — | 0.600 | 20s | OK |
| DELIVERY | 221,335 | 0 | — | 0.600 | 5s | OK |
| DELIVERY_BG | 39,564 | 0 | — | 2895.600 | 85s | BREACH |

## 8. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 8.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 15350.3 | 20088.2 | 11113.5 |
| SELECT ops / s | 9927.7 | 12957.5 | 7217.1 |
| INSERT ops / s | 2249.2 | 2922.7 | 1625.7 |
| UPDATE ops / s | 3077.2 | 4064.5 | 2199.0 |
| DELETE ops / s | 96.1 | 143.6 | 61.4 |

![SQL ops / s](./sql_ops.png)

### 8.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位按峰值自动换算。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 1.53 MB/s | 2.01 MB/s | 1.11 MB/s |
| Bytes Out | 686.0 KB/s | 894.6 KB/s | 495.8 KB/s |

![SQL Byte Traffic](./sql_bytes.png)

### 8.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 155.0 | 389.0 | 85.0 |

![客户端延迟 SQL Max](./sql_latency.png)

### 8.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 223157 | 0 | 48.3 | 1.0 | `SELECT o_id, o_entry_d, o_carrier_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_c_id = ? ORDER BY o_id D...` |
| SELECT | 224257 | 0 | 29.8 | 1.0 | `SELECT count(*) AS low_stock FROM (SELECT s_w_id, s_i_id, s_quantity FROM bmsql_stock WHERE s_w_id = ? AND s_quantity...` |
| SELECT | 404155 | 0 | 12.6 | 1.0 | `SELECT no_o_id FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? ORDER BY no_o_id ASC` |
| UPDATE | 2351502 | 0 | 11.3 | 10.0 | `UPDATE bmsql_stock SET s_quantity = ?, s_ytd = s_ytd + ?, s_order_cnt = s_order_cnt + 1, s_remote_cnt = s_remote_cnt ...` |
| UPDATE | 404154 | 0 | 8.2 | 10.0 | `UPDATE bmsql_order_line SET ol_delivery_d = ? WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| UPDATE | 2298284 | 0 | 6.1 | 1.0 | `UPDATE bmsql_district SET d_ytd = d_ytd + ? WHERE d_w_id = ? AND d_id = ?` |
| SELECT | 2351546 | 0 | 5.9 | 1.0 | `SELECT d_tax, d_next_o_id FROM bmsql_district WHERE d_w_id = ? AND d_id = ? FOR UPDATE` |
| UPDATE | 2298282 | 0 | 3.5 | 1.0 | `UPDATE bmsql_warehouse SET w_ytd = w_ytd + ? WHERE w_id = ?` |
| SELECT | 2351544 | 0 | 3.1 | 1.0 | `SELECT c_discount, c_last, c_credit, w_tax FROM bmsql_customer JOIN bmsql_warehouse ON (w_id = c_w_id) WHERE c_w_id =...` |
| SELECT | 404154 | 0 | 3.1 | 1.0 | `SELECT sum(ol_amount) AS sum_ol_amount FROM bmsql_order_line WHERE ol_w_id = ? AND ol_d_id = ? AND ol_o_id = ?` |
| SELECT | 1513271 | 0 | 3.1 | 2.4 | `SELECT c_id FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_last = ? ORDER BY c_first` |
| SELECT | 223156 | 0 | 2.9 | 10.0 | `SELECT ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d FROM bmsql_order_line WHERE ol_w_id = ? AND ol_...` |
| INSERT | 2351501 | 0 | 2.8 | 0.0 | `INSERT INTO bmsql_order_line (ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ...` |
| SELECT | 223162 | 0 | 2.5 | 1.0 | `SELECT c_first, c_middle, c_last, c_balance FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| UPDATE | 404155 | 0 | 2.5 | 1.0 | `UPDATE bmsql_oorder SET o_carrier_id = ? WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| UPDATE | 404154 | 0 | 2.1 | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance + ?, c_delivery_cnt = c_delivery_cnt + 1 WHERE c_w_id = ? AND c_d_id ...` |
| SELECT | 2298282 | 0 | 1.9 | 1.0 | `SELECT c_first, c_middle, c_last, c_street_1, c_street_2, c_city, c_state, c_zip, c_phone, c_since, c_credit, c_credi...` |
| DELETE | 404155 | 0 | 1.9 | 1.0 | `DELETE FROM bmsql_new_order WHERE no_w_id = ? AND no_d_id = ? AND no_o_id = ?` |
| SELECT | 230807 | 0 | 1.8 | 1.0 | `SELECT c_data FROM bmsql_customer WHERE c_w_id = ? AND c_d_id = ? AND c_id = ?` |
| SELECT | 23519741 | 0 | 1.6 | 1.0 | `SELECT i_price, i_name, i_data FROM bmsql_item WHERE i_id = ?` |
| SELECT | 2327772 | 0 | 1.6 | 1.0 | `SELECT s_quantity, s_data, s_dist_01, s_dist_02, s_dist_03, s_dist_04, s_dist_05, s_dist_06, s_dist_07, s_dist_08, s_...` |
| INSERT | 2351543 | 0 | 1.4 | 1.0 | `INSERT INTO bmsql_oorder (o_id, o_d_id, o_w_id, o_c_id, o_entry_d, o_ol_cnt, o_all_local) VALUES (?, ?, ?, ?, ?, ?, ?)` |
| INSERT | 2351543 | 0 | 1.0 | 1.0 | `INSERT INTO bmsql_new_order (no_o_id, no_d_id, no_w_id) VALUES (?, ?, ?)` |
| INSERT | 2298277 | 0 | 1.0 | 1.0 | `INSERT INTO bmsql_history (h_c_id, h_c_d_id, h_c_w_id, h_d_id, h_w_id, h_date, h_amount, h_data) VALUES (?, ?, ?, ?, ...` |
| UPDATE | 2067473 | 0 | 0.2 | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt...` |
| UPDATE | 230806 | 0 | 0.2 | 1.0 | `UPDATE bmsql_customer SET c_balance = c_balance - ?, c_ytd_payment = c_ytd_payment + ?, c_payment_cnt = c_payment_cnt...` |
| SELECT | 2298283 | 0 | 0.1 | 1.0 | `SELECT d_name, d_street_1, d_street_2, d_city, d_state, d_zip FROM bmsql_district WHERE d_w_id = ? AND d_id = ?` |
| SELECT | 2298282 | 0 | 0.1 | 1.0 | `SELECT w_name, w_street_1, w_street_2, w_city, w_state, w_zip FROM bmsql_warehouse WHERE w_id = ?` |
| SELECT | 404155 | 0 | 0.1 | 1.0 | `SELECT o_c_id FROM bmsql_oorder WHERE o_w_id = ? AND o_d_id = ? AND o_id = ?` |
| UPDATE | 2351543 | 0 | 0.1 | 1.0 | `UPDATE bmsql_district SET d_next_o_id = d_next_o_id + 1 WHERE d_w_id = ? AND d_id = ?` |

共 30 条归一化语句；上表展示延迟最高的 30 条。

## 9. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-09-23 16:12:53 +0800 | 已创建 | experiment created |
| 2026-09-23 16:12:53 +0800 | 准备中 | driver.prepare() |
| 2026-09-23 16:38:29 +0800 | 准备中 | host metrics collector started on 3 node(s) |
| 2026-09-23 16:38:29 +0800 | 预热 | starting load + governor |
| 2026-09-23 16:39:31 +0800 | 发压运行 | baseline window |
| 2026-09-23 17:37:19 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-09-23 17:37:49 +0800 | 已完成 | experiment completed |

## 10. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`
- UI build：`0.1.0-SNAPSHOT built 2026-09-18T06:00:41Z`
- standalone_ui：`True`

---

*由 habench-ha-report / generate_ha_report.py 自动生成。*
