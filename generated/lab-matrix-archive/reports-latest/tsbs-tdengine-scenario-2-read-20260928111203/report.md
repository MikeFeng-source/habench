# Habench TSBS 时序负载报告：tsbs-tdengine-scenario-2-read

- **测试时间**：2026-09-28 11:13:03 +0800 ~ 2026-09-28 11:18:03 +0800
- **生成时间**：2026-09-29 15:10:56 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`tsbs-tdengine-scenario-2-read-20260928111203`
- **压测场景**：TSBS 时序写入（cpu-only）· 压力
- **run_id**：`tsbs-tdengine-scenario-2-read-20260928111203`
- **source_ref**：`/home/blackhole/project/go/src/github.com/habench/generated/compare/tsbs-scenarios/tsbs-tdengine-scenario-2-read.yaml`
- **报告模板**：时序负载（TSBS · rows/s）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过（峰值 rows/s 23795.2，平均 rows/s 23478.7）**
- **说明**：主指标为 **TSBS 行吞吐（rows/s）**，不是 OLTP 事务 TPS；批量写时 SQL ops 常 ≪ rows/s。结论须写明 rows/s，勿与 Sysbench/TPC-C TPS 横比。本实验未启用一致性校验。

## 测试场景说明

本报告为 **TSBS 时序负载测试**（场景：TSBS 时序写入（cpu-only）· 压力）。useCase=cpu-only，本轮以 **读（query suite）** 为主。主指标是 **行吞吐 rows/s**（数据行/秒），**不是** OLTP 事务 TPS；批量写入时 SQL ops 常远小于 rows/s，不宜与 Sysbench/TPC-C 横比。

| 项 | 值 |
| --- | --- |
| 测试是什么 | 时序负载（TSBS；主指标 rows/s，非 OLTP 事务 TPS） |
| 场景标签 | TSBS 时序写入（cpu-only）· 压力 |
| 主要看什么 | TSBS 行吞吐 rows/s；附 JDBC SQL ops（常因批量写而 ≪ rows/s） |
| 测试时间 | 2026-09-28 11:13:03 +0800 ~ 2026-09-28 11:18:03 +0800 |
| 限速 | 关闭（满速） |
| 规模 / 时长 | tsbs workers=10 · warmup=60s · run=300s |
| 故障注入 | 无 |
| 报告模板 | 时序负载（TSBS · rows/s） |

> 详细发压参数见下文「2.2 测试场景与发压配置」。**测试时间**为实验实际起止，不是报告生成时间。

## 1. 发压时序图

未生成时序图（无 rows/s 数据或 matplotlib 不可用）。

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | TDengine |
| 数据库版本 | TDengine 3.3.6.13 |
| 连接策略 | failover |
| JDBC / 连接 URL | `jdbc:TAOS-RS://10.110.105.75:6042/` |
| JDBC 驱动（Maven） | `com.taosdata.jdbc:taos-jdbcdriver:3.2.11` |
| JDBC 驱动类 | `com.taosdata.jdbc.rs.RestfulDriver` |
| 协议 | jdbc:TAOS-RS |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 3 |
| 连接地址（主机:端口） | — |
| 发压并发 | tsbs workers=10 |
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
| 测试类型 | 时序负载（TSBS；主指标 rows/s，非 OLTP 事务 TPS） |
| 限速 | 关闭（无限流 / 满速发压） |
| 发压 workers | 10 |
| TSBS target | TDengine |
| useCase | cpu-only |
| runQueries | 是 |
| 阶段时长 | load=0s · warmup=60s · run=300s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | — |
| 初始化数据量 | scale=4000 · 时间窗 2016-01-01T00:00:00Z → 2016-01-05T00:00:00Z · generate_data=True |
| 是否建表/灌数 | 否 / 跳过（已有数据） |

## 3. 数据库节点硬件配置

未采集节点硬件信息。

## 4. 主机资源使用（压测过程）

无主机资源时序（未开启 `collectHostMetrics` 或取回失败）。

## 5. 数据目录占用

无目录占用数据（未开启 `collectHostMetrics` 或取回失败）。

## 6. 性能结果

> **指标口径**：主指标为 **TSBS 行吞吐（rows/s）**：写入/加载的数据行每秒，**不是** Sysbench/TPC-C 的事务 TPS。批量写入时 JDBC「SQL ops/s」常远小于 rows/s（一条 SQL 可带多行），二者不可直接等价。不宜与 OLTP 报告的 TPS 横比。

| 指标 | 值 |
| --- | --- |
| 平均 rows/s（窗口 · TSBS 行吞吐） | 23478.7 |
| 峰值 rows/s（窗口 max） | 23795.2 |
| 最低 rows/s（窗口 min） | 23478.7 |
| 采样点数 | 1 |
| 驱动 Total Ops | 9380000 |
| 驱动 Total errors | 0 |

## 7. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

> **无发压端 SQL 时序**：依赖 Console `/api/ts/query`（`driver.sql.*`）或同目录 `driver_sql.json` sidecar。常见原因：① 实验时未启动 UI（`runUIServer.sh`）；② `HABENCH_UI_INGEST=0` 关闭了推送；③ 离线 `--from-json` 重生成且无 sidecar。TPS 可从 `benchmark.log` 回填，但 SQL ops / 流量 / 延迟没有日志回退源。

### 7.1 SQL ops / s

JDBC 成功执行的语句速率（次/秒）。**与 TSBS rows/s 不同**：批量写时常远小于 rows/s（一条 INSERT 可含多行）；勿把 SQL ops 当作行吞吐，也勿与 OLTP 事务 TPS 混淆。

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
| — | 1 | 0 | 0.0 | 0.0 | `CREATE DATABASE IF NOT EXISTS benchmark KEEP ? PRECISION ?` |
| — | 1 | 0 | 0.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_0 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,ser...` |
| — | 1 | 0 | 0.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_2 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,ser...` |
| — | 1 | 0 | 0.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_9 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,ser...` |
| — | 1 | 0 | 0.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_5 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,ser...` |
| — | 1 | 0 | 0.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_7 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,ser...` |
| — | 1 | 0 | 0.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_1 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,ser...` |
| — | 1 | 0 | 0.0 | 0.0 | `CREATE TABLE IF NOT EXISTS host_3 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,ser...` |
| — | 346 | 0 | 0.0 | 0.0 | `INSERT INTO host_2 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?...` |
| — | 346 | 0 | 0.0 | 0.0 | `INSERT INTO host_8 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?...` |
| — | 346 | 0 | 0.0 | 0.0 | `INSERT INTO host_1 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?...` |
| — | 346 | 0 | 0.0 | 0.0 | `INSERT INTO host_0 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?...` |
| — | 346 | 0 | 0.0 | 0.0 | `INSERT INTO host_9 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?...` |
| — | 346 | 0 | 0.0 | 0.0 | `INSERT INTO host_4 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?...` |
| — | 346 | 0 | 0.0 | 0.0 | `INSERT INTO host_3 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?...` |

共 15 条归一化语句；上表展示延迟最高的 15 条。

## 8. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-09-28 11:12:03 +0800 | 已创建 | offline rewrite |
| 2026-09-28 11:13:03 +0800 | 发压运行 | steady |
| 2026-09-28 11:18:03 +0800 | 已完成 | completed |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`

---

*由 habench-ha-report / generate_ha_report.py 自动生成。*
