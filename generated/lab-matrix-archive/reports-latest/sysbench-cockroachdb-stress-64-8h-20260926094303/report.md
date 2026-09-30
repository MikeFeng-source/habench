# Habench 压力性能测试报告：sysbench-cockroachdb-stress-64-8h

- **测试时间**：2026-09-26 09:48:03 +0800 ~ 2026-09-26 17:48:03 +0800
- **生成时间**：2026-09-29 15:10:55 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-cockroachdb-stress-64-8h-20260926094303`
- **压测场景**：Sysbench OLTP（mixed OLTP） · 压力
- **run_id**：`sysbench-cockroachdb-stress-64-8h-20260926094303`
- **source_ref**：`/home/blackhole/project/go/src/github.com/habench/generated/compare/sysbench-stress/sysbench-cockroachdb-stress-64-8h.yaml`
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过（峰值 TPS 200771.7，平均 TPS 198374.0）**
- **说明**：不限速满速发压；结论须写明 TPS。本实验未启用一致性校验。

## 测试场景说明

本报告为 **Sysbench OLTP 压力测试**（场景：Sysbench OLTP（mixed OLTP） · 压力）。线程=64，表=4×10000 行；不限速测极限吞吐，主要观察 **仅成功 TPS** 与发压端 SQL ops/延迟。

| 项 | 值 |
| --- | --- |
| 测试是什么 | 压力测试（不限速，测极限吞吐） |
| 场景标签 | Sysbench OLTP（mixed OLTP） · 压力 |
| 主要看什么 | 仅成功 TPS（及 TPC-C 时的仅成功 tpmC）；附失败数/失败率 |
| 测试时间 | 2026-09-26 09:48:03 +0800 ~ 2026-09-26 17:48:03 +0800 |
| 限速 | 关闭（满速） |
| 规模 / 时长 | sysbench threads=64 · 表 4×10000 行 · warmup=300s · run=28800s |
| 故障注入 | 无 |
| 报告模板 | 压力测试（stress） |

> 详细发压参数见下文「2.2 测试场景与发压配置」。**测试时间**为实验实际起止，不是报告生成时间。

## 1. 发压时序图

未生成时序图（无 TPS 数据或 matplotlib 不可用）。

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | CockroachDB |
| 数据库版本 | v25.4.3 |
| 版本来源 | 实验室矩阵默认（本次未采集到 SSH 版本；见 DB-VERSIONS-AND-CONFIG.md） |
| 连接策略 | multi-host |
| JDBC / 连接 URL | `jdbc:postgresql://10.110.105.75:26367,10.110.105.76:26368,10.110.105.77:26369/defaultdb?sslmode=disable&loadBalanceHosts=true&targetServerType=any&connectTimeout=2&loginTimeout=2&socketTimeout=30` |
| JDBC 驱动（Maven） | `org.postgresql:postgresql:42.7.1` |
| JDBC 驱动类 | `org.postgresql.Driver` |
| 协议 | jdbc:postgresql |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 3 |
| 连接地址（主机:端口） | 10.110.105.75:26367, 10.110.105.76:26368, 10.110.105.77:26369 |
| 发压并发 | sysbench threads=64 |
| 连接分配说明 | multi-host 负载均衡；发压并发合计 64，下表按节点均分（≈）。 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | cluster-n1 | root | 10.110.105.75:26367 | ≈22 |
| 2 | cluster-n2 | root | 10.110.105.76:26368 | ≈21 |
| 3 | cluster-n3 | root | 10.110.105.77:26369 | ≈21 |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 压测场景 | Sysbench OLTP（mixed OLTP） · 压力 |
| 测试类型 | 压力测试（不限速，测极限吞吐） |
| 限速 | 关闭（无限流 / 满速发压） |
| 发压线程数（连接数） | 64 |
| 表数 / 表前缀 | 4 / sbtest |
| 每表初始行数 | 10000 |
| recreateSchema | 是 |
| 负载混合 | mixed OLTP |
| mix 权重 | point_select=10, simple_range=15, sum_range=5, order_range=5, distinct_range=5, index_update=15, non_index_update=15, delete=15, insert=15 |
| 阶段时长 | load=0s · warmup=300s · run=28800s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | — |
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
| 平均 TPS（窗口 · 驱动计数，含失败） | 198374.0 |
| 峰值 TPS（窗口 max · 含失败） | 200771.7 |
| 最低 TPS（窗口 min · 含失败） | 133111.4 |
| 采样点数 | 1 |
| 驱动 Total Ops | 5732632803 |
| 驱动 Total errors | 5567581574 |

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
| — | 30647606 | 0 | 0.0 | 0.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 9681597 | 0 | 0.0 | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 9670755 | 0 | 0.0 | 0.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 9680721 | 0 | 0.0 | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 29050543 | 0 | 0.0 | 0.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 29065671 | 0 | 0.0 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 29084126 | 0 | 0.0 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| — | 29075549 | 0 | 0.0 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 19375480 | 0 | 0.0 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

## 8. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-09-26 09:43:03 +0800 | 已创建 | offline rewrite |
| 2026-09-26 09:48:03 +0800 | 发压运行 | steady |
| 2026-09-26 17:48:03 +0800 | 已完成 | completed |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`

---

*由 habench-ha-report / generate_ha_report.py 自动生成。*
