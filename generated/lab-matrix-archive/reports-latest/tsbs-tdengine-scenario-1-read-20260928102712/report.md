# Habench 压力性能测试报告：tsbs-tdengine-scenario-1-read

- **生成时间**：2026-09-28 18:43:58 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`tsbs-tdengine-scenario-1-read-20260928102712`
- **压测场景**：TSBS 时序写入（cpu-only）· 压力
- **run_id**：`tsbs-tdengine-scenario-1-read-20260928102712`
- **source_ref**：`/data/fyx/habench/generated/compare/tsbs-scenarios/tsbs-tdengine-scenario-1-read.yaml`
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过（峰值 TPS 23814.3，平均 TPS 23105.4）**
- **说明**：不限速满速发压；结论须写明 TPS。本实验未启用一致性校验。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | TDengine |
| 数据库版本 | — |
| 连接策略 | failover |
| JDBC URL | `jdbc:TAOS-RS://10.110.105.75:6042/` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 3 |
| 连接地址（主机:端口） | — |
| 发压并发 | 10 |
| 连接分配说明 | 发压并发合计 10，下表按节点均分。 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | db-n1 | root | — | 4 |
| 2 | db-n2 | root | — | 3 |
| 3 | db-n3 | root | — | 3 |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 压测场景 | TSBS 时序写入（cpu-only）· 压力 |
| 测试类型 | 压力测试（不限速，测极限吞吐） |
| 限速 | 关闭（无限流 / 满速发压） |
| 发压 workers | 10 |
| TSBS target | TDengine |
| useCase | cpu-only |
| runQueries | 是 |
| 阶段时长 | load=0s · warmup=60s · run=300s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 32.5 s（跳过灌数） |
| 初始化数据量 | scale=100 · 时间窗 2016-01-01T00:00:00Z → 2016-02-01T00:00:00Z · generate_data=True |
| 是否建表/灌数 | 否 / 跳过（已有数据） |

## 3. 数据库节点硬件配置

未采集节点硬件信息。

## 4. 主机资源使用（压测过程）

![CPU](./host_cpu.png)

![Memory](./host_mem.png)

![Disk IO](./host_disk_io.png)

| 主机 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- |
| server75 | 2.4 / 2.9 | 25.2 / 25.3 | 3.99 KB/s · peak 3.99 KB/s | 2.34 MB/s · peak 6.58 MB/s |
| server76 | 0.9 / 1.4 | 7.7 / 7.7 | 3.99 KB/s · peak 4.00 KB/s | 953.71 KB/s · peak 4.16 MB/s |
| worker77 | 0.9 / 1.1 | 58.2 / 58.3 | 3.99 KB/s · peak 4.00 KB/s | 2.50 MB/s · peak 6.42 MB/s |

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
| 平均 TPS（窗口 · 驱动计数，含失败） | 23105.4 |
| 峰值 TPS（窗口 max · 含失败） | 23814.3 |
| 最低 TPS（窗口 min · 含失败） | 22634.4 |
| 采样点数 | 70 |
| 驱动 Total Ops | 9241000 |
| 驱动 Total errors | 0 |
| 驱动末次 TPS（快照） | 23079.2 |

## 7. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 7.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 202.2 | 237.7 | 149.5 |
| SELECT ops / s | 0.0 | 0.0 | 0.0 |
| INSERT ops / s | 202.2 | 237.7 | 149.5 |
| UPDATE ops / s | 0.0 | 0.0 | 0.0 |
| DELETE ops / s | 0.0 | 0.0 | 0.0 |

![SQL ops / s](./sql_ops.png)

### 7.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位按峰值自动换算。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 897.0 KB/s | 1.05 MB/s | 663.4 KB/s |
| Bytes Out | 0 B/s | 0 B/s | 0 B/s |

![SQL Byte Traffic](./sql_bytes.png)

### 7.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 9.0 | 62.5 | 2.8 |

![客户端延迟 SQL Max](./sql_latency.png)

### 7.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| OTHER | 1 | 0 | 5.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_0 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,ser...` |
| OTHER | 1 | 0 | 5.0 | 0.0 | `CREATE DATABASE IF NOT EXISTS benchmark KEEP ? PRECISION ?` |
| OTHER | 1 | 0 | 4.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_1 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,ser...` |
| OTHER | 1 | 0 | 4.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_5 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,ser...` |
| OTHER | 1 | 0 | 4.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_9 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,ser...` |
| OTHER | 1 | 0 | 4.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_4 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,ser...` |
| OTHER | 1 | 0 | 4.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_8 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,ser...` |
| OTHER | 1 | 0 | 4.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_3 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,ser...` |
| OTHER | 1 | 0 | 4.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_7 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,ser...` |
| OTHER | 1 | 0 | 4.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_2 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,ser...` |
| OTHER | 1 | 0 | 4.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_6 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,ser...` |
| OTHER | 1 | 0 | 3.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_11 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,se...` |
| OTHER | 1 | 0 | 3.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_40 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,se...` |
| OTHER | 1 | 0 | 3.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_35 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,se...` |
| OTHER | 1 | 0 | 3.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_44 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,se...` |
| OTHER | 1 | 0 | 3.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_25 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,se...` |
| OTHER | 1 | 0 | 3.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_29 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,se...` |
| OTHER | 1 | 0 | 3.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_53 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,se...` |
| OTHER | 1 | 0 | 3.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_26 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,se...` |
| OTHER | 1 | 0 | 3.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_27 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,se...` |
| OTHER | 1 | 0 | 3.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_30 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,se...` |
| OTHER | 1 | 0 | 3.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_41 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,se...` |
| OTHER | 1 | 0 | 3.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_45 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,se...` |
| INSERT | 2679 | 0 | 2.6 | 100.0 | `INSERT INTO host_8 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?...` |
| INSERT | 2679 | 0 | 2.6 | 100.0 | `INSERT INTO host_4 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?...` |
| INSERT | 2679 | 0 | 2.6 | 100.0 | `INSERT INTO host_0 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?...` |
| INSERT | 2679 | 0 | 2.6 | 100.0 | `INSERT INTO host_3 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?...` |
| INSERT | 2679 | 0 | 2.6 | 100.0 | `INSERT INTO host_2 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?...` |
| INSERT | 2679 | 0 | 2.6 | 100.0 | `INSERT INTO host_30 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,...` |
| INSERT | 2679 | 0 | 2.6 | 100.0 | `INSERT INTO host_9 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?...` |

共 134 条归一化语句；上表展示延迟最高的 30 条。

## 8. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-09-28 18:27:12 +0800 | 已创建 | experiment created |
| 2026-09-28 18:27:12 +0800 | 准备中 | driver.prepare() |
| 2026-09-28 18:27:44 +0800 | 准备中 | host metrics collector started on 3 node(s) |
| 2026-09-28 18:27:44 +0800 | 预热 | starting load + governor |
| 2026-09-28 18:28:44 +0800 | 发压运行 | baseline window |
| 2026-09-28 18:34:02 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-09-28 18:34:32 +0800 | 已完成 | experiment completed |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`
- UI build：`0.1.0-SNAPSHOT built 2026-09-18T06:00:41Z`
- standalone_ui：`True`

---

*由 habench-ha-report / generate_ha_report.py 自动生成。*
