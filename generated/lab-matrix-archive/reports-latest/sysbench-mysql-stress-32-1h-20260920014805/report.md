# Habench 压力性能测试报告：sysbench-mysql-stress-32-1h

- **生成时间**：2026-09-20 10:56:14 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-mysql-stress-32-1h-20260920014805`
- **压测场景**：Sysbench OLTP（mixed OLTP） · 压力
- **run_id**：`sysbench-mysql-stress-32-1h-20260920014805`
- **source_ref**：`/data/fyx/habench/generated/compare/sysbench-stress/sysbench-mysql-stress-32-1h.yaml`
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过（峰值 TPS 45126.4，平均 TPS 39148.3）**
- **说明**：不限速满速发压；结论须写明 TPS。本实验未启用一致性校验。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | MySQL |
| 数据库版本 | — |
| 连接策略 | failover |
| JDBC URL | `jdbc:mysql://10.110.105.75:3306/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&connectTimeout=2000&socketTimeout=120000` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 1 |
| 连接地址（主机:端口） | 10.110.105.75:3306 |
| 发压并发 | sysbench threads=32 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | db-n1 | root | 10.110.105.75:3306 | 32 |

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
| PREPARING 阶段耗时 | 2.4 s（含建表/灌数） |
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
| server75 | 19.8 / 21.1 | 4.9 / 5.0 | 201.07 KB/s · peak 26.30 MB/s | 144.57 MB/s · peak 161.39 MB/s |

## 5. 数据目录占用

- **初始目录大小**（prepare/drop 之后）：0 B
- **结束目录大小**：0 B
- **目录增长**（结束 − 初始）：0 B
- **压缩比**：不适用（当前负载为 `mixed OLTP`；非纯 insert 场景不计算压缩比，仅给出目录使用情况）

| 主机 | 初始目录 | 结束目录 | 目录增长 | 数据盘 |
| --- | --- | --- | --- | --- |
| server75 | 0 B | 0 B | 0 B | sdc |

## 6. 性能结果

| 指标 | 值 |
| --- | --- |
| 平均 TPS（窗口 · 驱动计数，含失败） | 39148.3 |
| 峰值 TPS（窗口 max · 含失败） | 45126.4 |
| 最低 TPS（窗口 min · 含失败） | 23194.1 |
| 采样点数 | 700 |
| 驱动 Total Ops | 137585966 |
| 驱动 Total errors | 0 |

## 7. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 7.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 38496.0 | 51967.4 | 19280.9 |
| SELECT ops / s | 13388.6 | 18049.6 | 6743.5 |
| INSERT ops / s | 10043.2 | 13553.2 | 5009.5 |
| UPDATE ops / s | 10042.6 | 13588.9 | 5039.1 |
| DELETE ops / s | 5021.6 | 6781.4 | 2488.8 |

![SQL ops / s](./sql_ops.png)

### 7.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位按峰值自动换算。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 1.72 MB/s | 2.32 MB/s | 861.2 KB/s |
| Bytes Out | 226.4 KB/s | 5.43 MB/s | 107.1 KB/s |

![SQL Byte Traffic](./sql_bytes.png)

### 7.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 35.1 | 226.2 | 9.3 |

![客户端延迟 SQL Max](./sql_latency.png)

### 7.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| INSERT | 44497129 | 0 | 1.5 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| SELECT | 7422630 | 0 | 0.0 | 0.2 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| DELETE | 22266588 | 0 | 0.0 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 7429693 | 0 | 0.0 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 22265777 | 0 | 0.0 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| SELECT | 14841350 | 0 | 0.0 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |
| SELECT | 22253396 | 0 | 0.0 | 0.2 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 22259146 | 0 | 0.0 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 7422035 | 0 | 0.0 | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

## 8. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-09-20 09:48:05 +0800 | 已创建 | experiment created |
| 2026-09-20 09:48:05 +0800 | 准备中 | driver.prepare() |
| 2026-09-20 09:48:07 +0800 | 准备中 | host metrics collector started on 1 node(s) |
| 2026-09-20 09:48:07 +0800 | 预热 | starting load + governor |
| 2026-09-20 09:48:27 +0800 | 发压运行 | baseline window |
| 2026-09-20 10:46:15 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-09-20 10:46:45 +0800 | 已完成 | experiment completed |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`
- UI build：`0.1.0-SNAPSHOT built 2026-09-18T06:00:41Z`
- standalone_ui：`True`

---

*由 habench-ha-report / generate_ha_report.py 自动生成。*
