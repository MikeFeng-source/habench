# HABenchmark 压力性能测试报告：sysbench-oceanbase-stress-128-30m

- **生成时间**：2026-08-04 16:13:15 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-oceanbase-stress-128-30m-20260804130104`
- **驱动**：sysbench
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**峰值 TPS 4802.2 · 平均 TPS 2186.4**
- **说明**：不限速满速发压结果；结论以吞吐指标为准（不做通过/不通过判定）。本实验未启用一致性校验。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | OceanBase |
| 数据库版本 | — |
| 连接策略 | round-robin |
| JDBC URL | `jdbc:mysql://10.110.105.75:2881/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&cachePrepStmts=true&prepStmtCacheSize=256&prepStmtCacheSqlLimit=2048&rewriteBatchedStatements=true&useUnicode=true&characterEncoding=utf-8&connectTimeout=2000&socketTimeout=120000` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 3 |
| 连接地址（主机:端口） | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 |
| 发压并发 | sysbench threads=128 |
| 连接分配说明 | 发压并发合计 128，下表按节点均分。 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | db-n1 | root@sys | 10.110.105.75:2881 | 43 |
| 2 | db-n2 | root@sys | 10.110.105.76:2881 | 43 |
| 3 | db-n3 | root@sys | 10.110.105.77:2881 | 42 |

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
| 阶段时长 | load=0s · warmup=120s · run=1650s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 50.7 s（含建表/灌数） |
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
| server75 | 2.4 / 3.8 | 4.9 / 5.3 | 84.55 KB/s · peak 2.85 MB/s | 8.40 MB/s · peak 21.48 MB/s |
| server76 | — / — | — / — | — | — |
| worker77 | — / — | — / — | — | — |

## 5. 数据目录占用

- **数据路径**：`/data/fyx/ssd/oceanbase`
- **压缩算法（注册表）**：lz4, zstd
- **初始目录大小**（prepare/drop 之后）：1006.75 GB
- **结束目录大小**：1006.75 GB
- **目录增长**（结束 − 初始）：196.00 KB
- **压缩比**：不适用（当前负载为 `mixed OLTP`；非纯 insert 场景不计算压缩比，仅给出目录使用情况）

| 主机 | 初始目录 | 结束目录 | 目录增长 | 数据盘 |
| --- | --- | --- | --- | --- |
| server75 | 270.33 GB | 270.33 GB | 72.00 KB | sdc |
| server76 | 271.96 GB | 271.96 GB | 64.00 KB | ubuntu--vg-ubuntu--lv |
| worker77 | 464.46 GB | 464.46 GB | 60.00 KB | ubuntu--vg-sda |

> **OceanBase clog**：redo 预分配日志（非业务数据）；整树 `du` 会虚高。正式对比只看 `data/sstable` + `data/slog`。

## 6. 性能结果

| 指标 | 值 |
| --- | --- |
| 平均 TPS（窗口） | 2186.4 |
| 峰值 TPS（窗口 max） | 4802.2 |
| 最低 TPS（窗口 min） | 13.9 |
| 采样点数 | 339 |

## 7. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 7.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 2198.9 | 5750.9 | 10.5 |
| SELECT ops / s | 771.4 | 1985.2 | 3.2 |
| INSERT ops / s | 558.9 | 1502.9 | 1.7 |
| UPDATE ops / s | 578.9 | 1500.1 | 3.0 |
| DELETE ops / s | 289.7 | 762.7 | 2.0 |

![SQL ops / s](./sql_ops.png)

### 7.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位按峰值自动换算。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 98.1 KB/s | 257.1 KB/s | 445 B/s |
| Bytes Out | 342.9 KB/s | 1.10 MB/s | 13.6 KB/s |

![SQL Byte Traffic](./sql_bytes.png)

### 7.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 1406.5 | 20168.3 | 38.2 |

![客户端延迟 SQL Max](./sql_latency.png)

### 7.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 190192 | 0 | 64.5 | 7.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 568933 | 0 | 63.0 | 7.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 189889 | 0 | 48.9 | 0.5 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 569486 | 0 | 48.6 | 0.1 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| UPDATE | 569923 | 0 | 48.4 | 0.1 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| DELETE | 570252 | 0 | 48.2 | 0.1 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 189340 | 0 | 48.2 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 380080 | 0 | 47.8 | 0.1 | `SELECT c FROM sbtest? WHERE id = ?` |
| INSERT | 1100259 | 0 | 41.2 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

## 8. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-08-04 13:01:04 +0800 | 已创建 | experiment created |
| 2026-08-04 13:01:04 +0800 | 准备中 | driver.prepare() |
| 2026-08-04 13:01:54 +0800 | 准备中 | host metrics collector started on 3 node(s) |
| 2026-08-04 13:01:54 +0800 | 预热 | starting load + governor |
| 2026-08-04 13:02:15 +0800 | 发压运行 | baseline window |
| 2026-08-04 13:30:03 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-08-04 13:30:33 +0800 | 已完成 | experiment completed |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
