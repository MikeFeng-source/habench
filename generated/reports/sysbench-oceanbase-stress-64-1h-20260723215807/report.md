# HABenchmark 压力性能测试报告：sysbench-oceanbase-stress-64-1h

- **生成时间**：2026-07-23 22:56:56 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-oceanbase-stress-64-1h-20260723215807`
- **驱动**：sysbench
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**峰值 TPS 4674.7 · 平均 TPS 2003.1**
- **说明**：不限速满速发压结果；结论以吞吐指标为准（不做通过/不通过判定）。本实验未启用一致性校验。

> **看图请打开同目录 [`report.html`](report.html)**（浏览器打开）。 Cursor / VS Code 的 Markdown 预览默认禁用 `data:` 图片，外链也常不渲染。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

文件：[`report_tps.png`](./report_tps.png) · 压力测试吞吐曲线。

![tpmC 时序](./report_tpmc.png)

文件：[`report_tpmc.png`](./report_tpmc.png) · TPC-C **tpmC**（= NOPM，New-Order/分钟）。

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
| JDBC 端点数 | 3 |
| 连接地址（主机:端口） | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 |
| 发压并发 | sysbench threads=64 |

| # | 名称 | 角色 | 用户 | 主机:端口 | JDBC URL |
| --- | --- | --- | --- | --- | --- |
| 1 | db-n1 | primary | root@sys | 10.110.105.75:2881 | `jdbc:mysql://10.110.105.75:2881/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&useUnicode=true&characterEncoding=utf-8&connectTimeout=2000&socketTimeout=120000` |
| 2 | db-n2 | replica | root@sys | 10.110.105.76:2881 | `jdbc:mysql://10.110.105.76:2881/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&useUnicode=true&characterEncoding=utf-8&connectTimeout=2000&socketTimeout=120000` |
| 3 | db-n3 | replica | root@sys | 10.110.105.77:2881 | `jdbc:mysql://10.110.105.77:2881/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&useUnicode=true&characterEncoding=utf-8&connectTimeout=2000&socketTimeout=120000` |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 驱动 / 场景 | sysbench |
| 测试类型 | 压力测试（不限速，测极限吞吐） |
| 限速 | 关闭（无限流 / 满速发压） |
| 发压线程数（连接数） | 64 |
| 表数 / 表前缀 | 4 / sbtest |
| 每表初始行数 | 10000 |
| recreateSchema | 是 |
| 负载混合 | mixed OLTP |
| mix 权重 | point_select=10, simple_range=15, sum_range=5, order_range=5, distinct_range=5, index_update=15, non_index_update=15, delete=15, insert=15 |
| 阶段时长 | load=0s · warmup=120s · run=3450s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 10.3 s（含建表/灌数） |
| 初始化数据量 | 4 表 × 10000 行/表 ≈ **40,000** 行（schema 灌数） |
| 是否建表/灌数 | recreateSchema=true |

## 3. 数据库节点硬件配置

未提供硬件信息。可用 `--meta` 指定，或加 `--collect-hw` 经 SSH 采集（需 YAML 中的 sshUser/sshPort/节点）。

## 4. 性能结果

压力测试关注满速发压下的吞吐与错误；**不以「稳态 TPS 基线」或 RTO/RPO 作为本报告核心指标**。 TPC-C 场景另报 **tpmC（= NOPM，New-Order/分钟）**。

| 指标 | 值 |
| --- | --- |
| 平均 TPS（窗口） | 2003.1 |
| 峰值 TPS（窗口 max） | 4674.7 |
| 最低 TPS（窗口 min） | 213.6 |
| 采样点数 | 712 |
| 平均 tpmC（窗口） | 0.0 |
| 峰值 tpmC（窗口 max） | 0.0 |
| 最低 tpmC（窗口 min） | 0.0 |
| 驱动 Total Ops | 0 |
| 驱动 Total errors | 0 |

## 5. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 5.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 1956.7 | 5383.1 | 158.0 |
| SELECT ops / s | 684.1 | 1863.6 | 56.3 |
| INSERT ops / s | 503.6 | 1413.3 | 24.8 |
| UPDATE ops / s | 512.3 | 1408.0 | 49.2 |
| DELETE ops / s | 256.6 | 715.0 | 27.7 |

![SQL ops / s](./sql_ops.png)

### 5.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位 B/s。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 87.4 KB/s | 240.3 KB/s | 6.7 KB/s |
| Bytes Out | 166.8 KB/s | 1.03 MB/s | 8.1 KB/s |

![SQL Byte Traffic](./sql_bytes.png)

### 5.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 256.7 | 2748.0 | 13.7 |

![客户端延迟 SQL Max](./sql_latency.png)

### 5.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 349368 | 0 | 18.5 | 3.8 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 1045613 | 0 | 18.2 | 3.8 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 348180 | 0 | 14.4 | 0.3 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 348376 | 0 | 14.1 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 1045534 | 0 | 14.1 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| DELETE | 1045976 | 0 | 14.0 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 698917 | 0 | 14.0 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |
| UPDATE | 1044785 | 0 | 14.0 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| INSERT | 2052161 | 0 | 13.4 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

## 6. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-07-23 21:58:07 +0800 | 已创建 | experiment created |
| 2026-07-23 21:58:07 +0800 | 准备中 | driver.prepare() |
| 2026-07-23 21:58:17 +0800 | 预热 | starting load + governor |
| 2026-07-23 21:58:37 +0800 | 发压运行 | baseline window |
| 2026-07-23 22:56:25 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-07-23 22:56:55 +0800 | 已完成 | experiment completed |

## 7. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`
- UI build：`0.1.0-SNAPSHOT built 2026-07-23T04:39:14Z`
- standalone_ui：`True`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
