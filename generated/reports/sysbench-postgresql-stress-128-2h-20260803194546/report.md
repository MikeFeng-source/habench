# HABenchmark 压力性能测试报告：sysbench-postgresql-stress-128-2h

- **生成时间**：2026-08-03 21:49:49 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-postgresql-stress-128-2h-20260803194546`
- **驱动**：sysbench
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**峰值 TPS 4882.0 · 平均 TPS 3415.8**
- **说明**：不限速满速发压结果；结论以吞吐指标为准（不做通过/不通过判定）。本实验未启用一致性校验。

> **指标口径（硬约束）**
>
> - **一致性 / RPO**：本报告中的「一致性验证」指**插入会计 / 行数对账（RPO）**，**不是** Jepsen 式事务线性一致性或隔离级别正确性。
> - **高可用（HA）**：正式 HA / RTO 对比**仅针对分布式数据库**；单机库不纳入正式 HA 报告矩阵。
> - **TSBS**：正式时序对比**仅针对时序数据库产品**；纯关系库不进入 TSBS 正式对比套件。
> - 规则源：`config/db-capabilities.yaml`。

> **看图请打开同目录 [`report.html`](report.html)**（浏览器打开）。 Cursor / VS Code 的 Markdown 预览默认禁用 `data:` 图片，外链也常不渲染。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

文件：[`report_tps.png`](./report_tps.png) · 压力测试吞吐曲线。

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | PostgreSQL |
| 数据库版本 | — |
| 连接策略 | multi-host |
| JDBC URL | `jdbc:postgresql://10.110.105.75:5432/postgres?sslmode=disable&loadBalanceHosts=true&targetServerType=any&connectTimeout=2&loginTimeout=2&socketTimeout=120` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 1 |
| 连接地址（主机:端口） | 10.110.105.75:5432 |
| 发压并发 | 128 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | cluster | postgres | 10.110.105.75:5432 | 128 |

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
| mix 权重 | point_select=10, simple_range=15, sum_range=5, order_range=5, distinct_range=5, index_update=15, non_index_update=15, delete=15, insert=15 |
| 阶段时长 | load=0s · warmup=120s · run=7050s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 10.9 s（含建表/灌数） |
| 初始化数据量 | 4 表 × 10000 行/表 ≈ **40,000** 行（schema 灌数） |
| 是否建表/灌数 | recreateSchema=true |

## 3. 数据库节点硬件配置

| 主机 | CPU | 内存 | 磁盘 | 内核 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | ?C | — | — | — |

<details><summary>采集原文</summary>

**10.110.105.75**

```
(ssh exit 255: ssh: connect to host 10.110.105.75 port 2233: Connection timed out)
```

</details>

## 4. 主机资源使用（压测过程）

远端节点本地采样（上传 `host_metrics_collector.sh`，压测中不反复 SSH；结束后取回 `metrics.csv`）。

| 主机 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | — / — | — / — | — | — |

## 5. 数据目录占用与压缩比

无 `datadir_size.json`。开启 `collectHostMetrics` 后由远端脚本在 start/stop 时 `du` 汇总。

## 6. 性能结果

压力测试关注满速发压下的吞吐与错误；**不以「稳态 TPS 基线」或 RTO/RPO 作为本报告核心指标**。 TPC-C 场景另报 **tpmC（= NOPM，New-Order/分钟）**。

| 指标 | 值 |
| --- | --- |
| 平均 TPS（窗口） | 3415.8 |
| 峰值 TPS（窗口 max） | 4882.0 |
| 最低 TPS（窗口 min） | 5.0 |
| 采样点数 | 1419 |
| 驱动 Total Ops | 7201116 |
| 驱动 Total errors | 100 |

## 7. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 7.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 3322.5 | 5600.9 | 359.8 |
| SELECT ops / s | 1161.2 | 1960.0 | 141.7 |
| INSERT ops / s | 855.0 | 1468.2 | 58.3 |
| UPDATE ops / s | 870.5 | 1480.3 | 102.4 |
| DELETE ops / s | 435.7 | 725.3 | 51.8 |

![SQL ops / s](./sql_ops.png)

### 7.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位 B/s。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 148.1 KB/s | 249.9 KB/s | 15.6 KB/s |
| Bytes Out | 283.6 KB/s | 1.11 MB/s | 5.4 KB/s |

![SQL Byte Traffic](./sql_bytes.png)

### 7.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 799.2 | 10847.0 | 13.3 |

![客户端延迟 SQL Max](./sql_latency.png)

### 7.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 362046 | 7 | 32.4 | 3.7 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 1084575 | 10 | 32.3 | 3.7 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 360242 | 5 | 24.0 | 0.3 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 359962 | 6 | 23.7 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 1083890 | 7 | 23.4 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| INSERT | 2128110 | 26 | 23.3 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| UPDATE | 1082748 | 15 | 23.3 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| DELETE | 1084295 | 13 | 23.2 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 723394 | 11 | 22.7 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

## 8. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-08-03 19:45:46 +0800 | 已创建 | experiment created |
| 2026-08-03 19:45:46 +0800 | 准备中 | driver.prepare() |
| 2026-08-03 19:45:57 +0800 | 准备中 | host metrics collector started on 1 node(s) |
| 2026-08-03 19:45:57 +0800 | 预热 | starting load + governor |
| 2026-08-03 19:46:17 +0800 | 发压运行 | baseline window |
| 2026-08-03 21:44:05 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-08-03 21:44:35 +0800 | 已完成 | experiment completed |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`
- UI build：`0.1.0-SNAPSHOT built 2026-08-03T11:25:24Z`
- standalone_ui：`True`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
