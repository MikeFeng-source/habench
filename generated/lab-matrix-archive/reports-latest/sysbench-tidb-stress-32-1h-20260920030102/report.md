# Habench 压力性能测试报告：sysbench-tidb-stress-32-1h

- **生成时间**：2026-09-20 12:09:58 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-tidb-stress-32-1h-20260920030102`
- **压测场景**：Sysbench OLTP（mixed OLTP） · 压力
- **run_id**：`sysbench-tidb-stress-32-1h-20260920030102`
- **source_ref**：`/data/fyx/habench/generated/compare/sysbench-stress/sysbench-tidb-stress-32-1h.yaml`
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过（峰值 TPS 17824.6，平均 TPS 17133.5）**
- **说明**：不限速满速发压；结论须写明 TPS。本实验未启用一致性校验。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | TiDB |
| 数据库版本 | — |
| 连接策略 | round-robin |
| JDBC URL | `jdbc:mysql://10.110.105.75:4000/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&tcpKeepAlive=true&connectTimeout=2000&socketTimeout=30000` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 3 |
| 连接地址（主机:端口） | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 |
| 发压并发 | 32 |
| 连接分配说明 | 发压并发合计 32，下表按节点均分。 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | db-n1 | root | 10.110.105.75:4000 | 11 |
| 2 | db-n2 | root | 10.110.105.76:4000 | 11 |
| 3 | db-n3 | root | 10.110.105.77:4000 | 10 |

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
| PREPARING 阶段耗时 | 14.0 s（含建表/灌数） |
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
| server75 | 21.3 / 23.1 | 5.1 / 5.3 | 4.02 KB/s · peak 5.58 KB/s | 41.40 MB/s · peak 63.67 MB/s |
| server76 | 19.8 / 21.7 | 6.9 / 7.1 | 5.85 KB/s · peak 634.29 KB/s | 28.11 MB/s · peak 55.14 MB/s |
| worker77 | 18.7 / 27.2 | 6.0 / 6.1 | 4.00 KB/s · peak 4.39 KB/s | 27.09 MB/s · peak 50.45 MB/s |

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
| 平均 TPS（窗口 · 驱动计数，含失败） | 17133.5 |
| 峰值 TPS（窗口 max · 含失败） | 17824.6 |
| 最低 TPS（窗口 min · 含失败） | 15510.4 |
| 采样点数 | 699 |
| 驱动 Total Ops | 60308739 |
| 驱动 Total errors | 0 |
| 驱动末次 TPS（快照） | 17783.4 |

## 7. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 7.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 16800.2 | 20847.8 | 11974.3 |
| SELECT ops / s | 5844.0 | 7207.2 | 4179.6 |
| INSERT ops / s | 4380.7 | 5443.3 | 3091.1 |
| UPDATE ops / s | 4383.6 | 5462.9 | 3114.3 |
| DELETE ops / s | 2191.8 | 2734.4 | 1552.6 |

![SQL ops / s](./sql_ops.png)

### 7.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位按峰值自动换算。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 750.9 KB/s | 931.8 KB/s | 535.4 KB/s |
| Bytes Out | 137.2 KB/s | 9.29 MB/s | 66.5 KB/s |

![SQL Byte Traffic](./sql_bytes.png)

### 7.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 29.3 | 126.0 | 3.7 |

![客户端延迟 SQL Max](./sql_latency.png)

### 7.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| INSERT | 19625026 | 0 | 1.9 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| SELECT | 3279488 | 0 | 1.3 | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 3279085 | 0 | 1.2 | 0.4 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 3278702 | 0 | 1.1 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 9828758 | 0 | 1.1 | 0.4 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| DELETE | 9831496 | 0 | 0.7 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| UPDATE | 9833126 | 0 | 0.7 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| UPDATE | 9832576 | 0 | 0.7 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 6555272 | 0 | 0.1 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

## 8. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-09-20 11:01:02 +0800 | 已创建 | experiment created |
| 2026-09-20 11:01:02 +0800 | 准备中 | driver.prepare() |
| 2026-09-20 11:01:16 +0800 | 准备中 | host metrics collector started on 3 node(s) |
| 2026-09-20 11:01:16 +0800 | 预热 | starting load + governor |
| 2026-09-20 11:01:36 +0800 | 发压运行 | baseline window |
| 2026-09-20 11:59:24 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-09-20 11:59:54 +0800 | 已完成 | experiment completed |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`
- UI build：`0.1.0-SNAPSHOT built 2026-09-18T06:00:41Z`
- standalone_ui：`True`

---

*由 habench-ha-report / generate_ha_report.py 自动生成。*
