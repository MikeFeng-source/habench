# Habench 压力性能测试报告：sysbench-tidb-stress-is80s20-128-2h

- **生成时间**：2026-09-21 01:47:23 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-tidb-stress-is80s20-128-2h-20260806220924`
- **压测场景**：Sysbench OLTP（mixed OLTP） · 压力
- **run_id**：`sysbench-tidb-stress-is80s20-128-2h-20260806220924`
- **source_ref**：`/data/fyx/habench/generated/compare/sysbench-stress/sysbench-tidb-stress-is80s20-128-2h.yaml`
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过**
- **说明**：不限速满速发压；结论须写明 TPS。本实验未启用一致性校验。

## 1. 发压时序图

未生成时序图（无 TPS 数据或 matplotlib 不可用）。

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
| 发压并发 | sysbench threads=128 |
| 连接分配说明 | 发压并发合计 128，下表按节点均分。 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | db-n1 | root | 10.110.105.75:4000 | 43 |
| 2 | db-n2 | root | 10.110.105.76:4000 | 43 |
| 3 | db-n3 | root | 10.110.105.77:4000 | 42 |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 压测场景 | Sysbench OLTP（mixed OLTP） · 压力 |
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

未采集节点硬件信息。

## 4. 主机资源使用（压测过程）

无主机资源时序（未开启 `collectHostMetrics` 或取回失败）。

## 5. 数据目录占用

无目录占用数据（未开启 `collectHostMetrics` 或取回失败）。

## 6. 性能结果

| 指标 | 值 |
| --- | --- |
| 窗口 TPS | 无时序数据 |
| 驱动 Total Ops | 2031168 |
| 驱动 Total errors | 0 |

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
| SELECT | 101553 | 0 | 441.2 | 1.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 304689 | 0 | 441.1 | 12.9 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 101816 | 0 | 438.0 | 13.1 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 101276 | 0 | 421.9 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 570280 | 0 | 12.1 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| UPDATE | 304269 | 0 | 9.0 | 0.1 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| DELETE | 305316 | 0 | 6.0 | 0.1 | `DELETE FROM sbtest? WHERE id = ?` |
| UPDATE | 304333 | 0 | 6.0 | 0.1 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 203298 | 0 | 4.6 | 0.1 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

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

- 输入 URL：`http://127.0.0.1:8080`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`
- UI build：`0.1.0-SNAPSHOT built 2026-09-18T06:00:41Z`
- standalone_ui：`True`

---

*由 habench-ha-report / generate_ha_report.py 自动生成。*
