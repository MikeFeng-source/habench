# HABenchmark 压力性能测试报告：sysbench-tidb-stress-is80s20-128-2h

- **生成时间**：2026-08-07 00:23:29 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-tidb-stress-is80s20-128-2h-20260806220924`
- **驱动**：sysbench
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**峰值 TPS 2718.1 · 平均 TPS 775.6**
- **说明**：不限速满速发压结果；结论以吞吐指标为准（不做通过/不通过判定）。本实验未启用一致性校验。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | TiDB |
| 数据库版本 | — |
| 连接策略 | round-robin |
| JDBC URL | `jdbc:mysql://10.110.105.75:4000/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&cachePrepStmts=true&prepStmtCacheSize=256&prepStmtCacheSqlLimit=2048&rewriteBatchedStatements=true&tcpKeepAlive=true&connectTimeout=2000&socketTimeout=120000` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 3 |
| 连接地址（主机:端口） | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 |
| 发压并发 | 128 |
| 连接分配说明 | 发压并发合计 128，下表按节点均分。 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | db-n1 | root | 10.110.105.75:4000 | 43 |
| 2 | db-n2 | root | 10.110.105.76:4000 | 43 |
| 3 | db-n3 | root | 10.110.105.77:4000 | 42 |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 驱动 / 场景 | sysbench |
| 测试类型 | 压力测试（不限速，测极限吞吐） |
| 限速 | 关闭（无限流 / 满速发压） |
| 发压线程数（连接数） | 128 |
| 表数 / 表前缀 | 4 / sbtest |
| 每表初始行数 | 10000 |
| recreateSchema | 是 |
| 负载混合 | mixed OLTP |
| mix 权重 | point_select=20, insert=80 |
| 阶段时长 | load=0s · warmup=120s · run=7050s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 48.1 s（含建表/灌数） |
| 初始化数据量 | 4 表 × 10000 行/表 ≈ **40,000** 行（schema 灌数） |
| 是否建表/灌数 | recreateSchema=true |

## 3. 数据库节点硬件配置

| 主机 | CPU | 内存 | 磁盘 | 内核 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | ?C | — | — | — |
| 10.110.105.76 | ?C | — | — | — |
| 10.110.105.77 | ?C | — | — | — |

<details><summary>采集原文</summary>

**10.110.105.75**

```
(ssh exit 255: ssh: connect to host 10.110.105.75 port 2233: Connection timed out)
```

**10.110.105.76**

```
(ssh exit 255: ssh: connect to host 10.110.105.76 port 2233: Connection timed out)
```

**10.110.105.77**

```
(ssh exit 255: ssh: connect to host 10.110.105.77 port 2233: Connection timed out)
```

</details>

## 4. 主机资源使用（压测过程）

| 主机 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | — / — | — / — | — | — |

## 5. 数据目录占用

- **初始目录大小**（prepare/drop 之后）：0 B
- **结束目录大小**：0 B
- **目录增长**（结束 − 初始）：0 B
- **压缩比**：不适用（当前负载为 `mixed OLTP`；非纯 insert 场景不计算压缩比，仅给出目录使用情况）

| 主机 | 初始目录 | 结束目录 | 目录增长 | 数据盘 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | 0 B | 0 B | 0 B | — |

## 6. 性能结果

| 指标 | 值 |
| --- | --- |
| 平均 TPS（窗口） | 775.6 |
| 峰值 TPS（窗口 max） | 2718.1 |
| 最低 TPS（窗口 min） | 4.3 |
| 采样点数 | 1419 |
| 驱动 Total Ops | 3714525 |
| 驱动 Total errors | 128 |

## 7. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 7.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 658.5 | 2926.8 | 12.2 |
| SELECT ops / s | 131.8 | 577.9 | 2.5 |
| INSERT ops / s | 526.8 | 2348.9 | 9.8 |
| UPDATE ops / s | 0.0 | 0.0 | 0.0 |
| DELETE ops / s | 0.0 | 0.0 | 0.0 |

![SQL ops / s](./sql_ops.png)

### 7.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位按峰值自动换算。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 33.5 KB/s | 148.8 KB/s | 621 B/s |
| Bytes Out | 20.0 KB/s | 88.1 KB/s | 378 B/s |

![SQL Byte Traffic](./sql_bytes.png)

### 7.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 855.4 | 9420.5 | 75.7 |

![客户端延迟 SQL Max](./sql_latency.png)

### 7.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| INSERT | 2971974 | 101 | 164.0 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| SELECT | 743175 | 27 | 160.3 | 1.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 2 条归一化语句；上表展示延迟最高的 2 条。

## 8. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-08-06 22:09:24 +0800 | 已创建 | experiment created |
| 2026-08-06 22:09:24 +0800 | 准备中 | driver.prepare() |
| 2026-08-06 22:10:12 +0800 | 准备中 | host metrics collector started on 3 node(s) |
| 2026-08-06 22:10:12 +0800 | 预热 | starting load + governor |
| 2026-08-06 22:10:32 +0800 | 发压运行 | baseline window |
| 2026-08-07 00:08:20 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-08-07 00:08:50 +0800 | 已完成 | experiment completed |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`
- UI build：`0.1.0-SNAPSHOT built 2026-08-04T01:25:14Z`
- standalone_ui：`True`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
