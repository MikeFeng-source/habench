# Habench 压力性能测试报告：sysbench-oceanbase-stress-32-1h

- **生成时间**：2026-09-20 14:36:56 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-oceanbase-stress-32-1h-20260920052838`
- **压测场景**：Sysbench OLTP（mixed OLTP） · 压力
- **run_id**：`sysbench-oceanbase-stress-32-1h-20260920052838`
- **source_ref**：`/data/fyx/habench/generated/compare/sysbench-stress/sysbench-oceanbase-stress-32-1h.yaml`
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过（峰值 TPS 17317.0，平均 TPS 15981.2）**
- **说明**：不限速满速发压；结论须写明 TPS。本实验未启用一致性校验。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | OceanBase |
| 数据库版本 | — |
| 连接策略 | round-robin |
| JDBC URL | `jdbc:mysql://10.110.105.75:2881/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&useUnicode=true&characterEncoding=utf-8&connectTimeout=2000&socketTimeout=120000` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 3 |
| 连接地址（主机:端口） | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 |
| 发压并发 | 32 |
| 连接分配说明 | 发压并发合计 32，下表按节点均分。 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | db-n1 | root@sys | 10.110.105.75:2881 | 11 |
| 2 | db-n2 | root@sys | 10.110.105.76:2881 | 11 |
| 3 | db-n3 | root@sys | 10.110.105.77:2881 | 10 |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 压测场景 | Sysbench OLTP（mixed OLTP） · 压力 |
| 测试类型 | 压力测试（不限速，测极限吞吐） |
| 限速 | 关闭（无限流 / 满速发压） |
| 发压线程数（连接数） | 32 |
| 表数 / 表前缀 | 4 / sbtest |
| 每表初始行数 | 10000 |
| recreateSchema | 是 |
| 负载混合 | mixed OLTP |
| mix 权重 | point_select=10, simple_range=15, sum_range=5, order_range=5, distinct_range=5, index_update=15, non_index_update=15, delete=15, insert=15 |
| 阶段时长 | load=0s · warmup=120s · run=3450s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 9.4 s（含建表/灌数） |
| 初始化数据量 | 4 表 × 10000 行/表 ≈ **40,000** 行（schema 灌数） |
| 是否建表/灌数 | recreateSchema=true |

## 3. 数据库节点硬件配置

未采集节点硬件信息。

## 4. 主机资源使用（压测过程）

![CPU](./host_cpu.png)

![Memory](./host_mem.png)

![Disk IO](./host_disk_io.png)

| 主机 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- |
| server75 | 4.7 / 6.0 | 5.3 / 5.4 | 2.35 MB/s · peak 81.54 MB/s | 23.95 MB/s · peak 60.86 MB/s |
| server76 | 9.0 / 9.9 | 6.5 / 6.5 | 2.19 MB/s · peak 99.83 MB/s | 24.93 MB/s · peak 72.89 MB/s |
| worker77 | 2.7 / 4.7 | 5.4 / 5.5 | 2.18 MB/s · peak 72.41 MB/s | 23.71 MB/s · peak 59.97 MB/s |

## 5. 数据目录占用

- **初始目录大小**（prepare/drop 之后）：0 B
- **结束目录大小**：0 B
- **目录增长**（结束 − 初始）：0 B
- **压缩比**：不适用（当前负载为 `mixed OLTP`；非纯 insert 场景不计算压缩比，仅给出目录使用情况）

| 主机 | 初始目录 | 结束目录 | 目录增长 | 数据盘 |
| --- | --- | --- | --- | --- |
| server75 | 0 B | 0 B | 0 B | sdc |
| server76 | 0 B | 0 B | 0 B | dm-0 |
| worker77 | 0 B | 0 B | 0 B | dm-1 |

## 6. 性能结果

| 指标 | 值 |
| --- | --- |
| 平均 TPS（窗口 · 驱动计数，含失败） | 15981.2 |
| 峰值 TPS（窗口 max · 含失败） | 17317.0 |
| 最低 TPS（窗口 min · 含失败） | 10175.4 |
| 采样点数 | 699 |
| 驱动 Total Ops | 56196642 |
| 驱动 Total errors | 0 |
| 驱动末次 TPS（快照） | 16392.6 |

## 7. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 7.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 15687.4 | 19942.7 | 4418.1 |
| SELECT ops / s | 5458.9 | 6957.1 | 1545.2 |
| INSERT ops / s | 4089.1 | 5228.1 | 1154.0 |
| UPDATE ops / s | 4093.3 | 5210.1 | 1133.5 |
| DELETE ops / s | 2046.1 | 2619.3 | 585.4 |

![SQL ops / s](./sql_ops.png)

### 7.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位按峰值自动换算。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 700.6 KB/s | 890.2 KB/s | 197.5 KB/s |
| Bytes Out | 153.7 KB/s | 12.46 MB/s | 24.5 KB/s |

![SQL Byte Traffic](./sql_bytes.png)

### 7.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 39.0 | 93.7 | 25.7 |

![客户端延迟 SQL Max](./sql_latency.png)

### 7.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| INSERT | 18178314 | 0 | 2.4 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| SELECT | 3037398 | 0 | 1.0 | 0.4 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| DELETE | 9108244 | 0 | 1.0 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 3037665 | 0 | 1.0 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 9108715 | 0 | 1.0 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| SELECT | 6073219 | 0 | 1.0 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |
| SELECT | 9106858 | 0 | 1.0 | 0.4 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 9107622 | 0 | 1.0 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 3038069 | 0 | 1.0 | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

## 8. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-09-20 13:28:38 +0800 | 已创建 | experiment created |
| 2026-09-20 13:28:38 +0800 | 准备中 | driver.prepare() |
| 2026-09-20 13:28:48 +0800 | 准备中 | host metrics collector started on 3 node(s) |
| 2026-09-20 13:28:48 +0800 | 预热 | starting load + governor |
| 2026-09-20 13:29:08 +0800 | 发压运行 | baseline window |
| 2026-09-20 14:26:56 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-09-20 14:27:26 +0800 | 已完成 | experiment completed |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`
- UI build：`0.1.0-SNAPSHOT built 2026-09-18T06:00:41Z`
- standalone_ui：`True`

---

*由 habench-ha-report / generate_ha_report.py 自动生成。*
