# Habench 压力性能测试报告：tsbs-influxdb-scenario-2-write

- **生成时间**：2026-09-29 16:00:36 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`tsbs-influxdb-scenario-2-write-20260929074222`
- **压测场景**：TSBS 时序写入（cpu-only）· 压力
- **run_id**：`tsbs-influxdb-scenario-2-write-20260929074222`
- **source_ref**：`/data/fyx/habench/generated/compare/tsbs-scenarios/tsbs-influxdb-scenario-2-write.yaml`
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过（峰值 TPS 10051.7，平均 TPS 10000.1）**
- **说明**：不限速满速发压；结论须写明 TPS。本实验未启用一致性校验。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | — |
| 数据库版本 | — |
| 连接策略 | failover |
| JDBC URL | `http://10.110.105.75:8181` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 1 |
| 连接地址（主机:端口） | — |
| 发压并发 | tsbs workers=10 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | db-n1 | — | — | 10 |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 压测场景 | TSBS 时序写入（cpu-only）· 压力 |
| 测试类型 | 压力测试（不限速，测极限吞吐） |
| 限速 | 关闭（无限流 / 满速发压） |
| 发压 workers | 10 |
| TSBS target | influxdb |
| useCase | cpu-only |
| runQueries | 否 |
| 阶段时长 | load=0s · warmup=60s · run=300s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 1.92 min（跳过灌数） |
| 初始化数据量 | scale=4000 · 时间窗 2016-01-01T00:00:00Z → 2016-01-05T00:00:00Z · generate_data=True |
| 是否建表/灌数 | 否 / 跳过（已有数据） |

## 3. 数据库节点硬件配置

未采集节点硬件信息。

## 4. 主机资源使用（压测过程）

![CPU](./host_cpu.png)

![Memory](./host_mem.png)

![Disk IO](./host_disk_io.png)

| 主机 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- |
| server75 | 1.4 / 2.1 | 54.6 / 54.7 | 24.00 KB/s · peak 803.75 KB/s | 2.47 MB/s · peak 15.64 MB/s |

## 5. 数据目录占用

- **初始目录大小**（prepare/drop 之后）：0 B
- **结束目录大小**：0 B
- **目录增长**（结束 − 初始）：0 B
- **压缩比**：不适用（当前负载为 `non-insert`；非纯 insert 场景不计算压缩比，仅给出目录使用情况）

| 主机 | 初始目录 | 结束目录 | 目录增长 | 数据盘 |
| --- | --- | --- | --- | --- |
| server75 | 0 B | 0 B | 0 B | sdc |

## 6. 性能结果

| 指标 | 值 |
| --- | --- |
| 平均 TPS（窗口 · 驱动计数，含失败） | 10000.1 |
| 峰值 TPS（窗口 max · 含失败） | 10051.7 |
| 最低 TPS（窗口 min · 含失败） | 9940.6 |
| 采样点数 | 70 |
| 驱动 Total Ops | 4041365 |
| 驱动 Total errors | 0 |

## 7. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 7.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 0.0 | 0.0 | 0.0 |
| SELECT ops / s | 0.0 | 0.0 | 0.0 |
| INSERT ops / s | 0.0 | 0.0 | 0.0 |
| UPDATE ops / s | 0.0 | 0.0 | 0.0 |
| DELETE ops / s | 0.0 | 0.0 | 0.0 |

![SQL ops / s](./sql_ops.png)

### 7.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位按峰值自动换算。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 2.98 MB/s | 3.51 MB/s | 2.31 MB/s |
| Bytes Out | 0 B/s | 0 B/s | 0 B/s |

![SQL Byte Traffic](./sql_bytes.png)

### 7.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 0.0 | 0.0 | 0.0 |

![客户端延迟 SQL Max](./sql_latency.png)

### 7.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| OTHER | 6900 | 0 | 998.8 | 0.0 | `write_lp` |

共 1 条归一化语句；上表展示延迟最高的 1 条。

## 8. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-09-29 15:42:22 +0800 | 已创建 | experiment created |
| 2026-09-29 15:42:22 +0800 | 准备中 | driver.prepare() |
| 2026-09-29 15:44:17 +0800 | 准备中 | host metrics collector started on 1 node(s) |
| 2026-09-29 15:44:17 +0800 | 预热 | starting load + governor |
| 2026-09-29 15:45:17 +0800 | 发压运行 | baseline window |
| 2026-09-29 15:50:35 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-09-29 15:51:05 +0800 | 已完成 | experiment completed |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`
- UI build：`0.1.0-SNAPSHOT built 2026-09-18T06:00:41Z`
- standalone_ui：`True`

---

*由 habench-ha-report / generate_ha_report.py 自动生成。*
