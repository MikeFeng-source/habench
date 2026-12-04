# Habench 压力性能测试报告：sysbench-postgresql-stress-64-1h

- **生成时间**：2026-09-20 18:18:00 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-postgresql-stress-64-1h-20260920090926`
- **压测场景**：Sysbench OLTP（mixed OLTP） · 压力
- **run_id**：`sysbench-postgresql-stress-64-1h-20260920090926`
- **source_ref**：`/data/fyx/habench/generated/compare/sysbench-stress/sysbench-postgresql-stress-64-1h.yaml`
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过（峰值 TPS 47490.2，平均 TPS 38176.3）**
- **说明**：不限速满速发压；结论须写明 TPS。本实验未启用一致性校验。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | PostgreSQL |
| 数据库版本 | — |
| 连接策略 | multi-host |
| JDBC URL | `jdbc:postgresql://10.110.105.75:5432/postgres?sslmode=disable&loadBalanceHosts=true&targetServerType=any&connectTimeout=2&loginTimeout=2&socketTimeout=30` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 1 |
| 连接地址（主机:端口） | 10.110.105.75:5432 |
| 发压并发 | 64 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | cluster | postgres | 10.110.105.75:5432 | 64 |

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
| 阶段时长 | load=0s · warmup=120s · run=3450s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 4.6 s（含建表/灌数） |
| 初始化数据量 | 4 表 × 10000 行/表 ≈ **40,000** 行（schema 灌数） |
| 是否建表/灌数 | recreateSchema=true |

## 3. 数据库节点硬件配置

| 主机 | CPU | 内存 | 磁盘 | 内核 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 41Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST; | Linux 6.8.0-86-generic x86_64 |

<details><summary>采集原文</summary>

**10.110.105.75**

```
CPU_COUNT=96
MODEL=Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz
MEM=755Gi total / 41Gi used
DISK=sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST;
UNAME=Linux 6.8.0-86-generic x86_64
```

</details>

## 4. 主机资源使用（压测过程）

![CPU](./host_cpu.png)

![Memory](./host_mem.png)

![Disk IO](./host_disk_io.png)

| 主机 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- |
| server75 | 12.2 / 15.0 | 5.5 / 5.6 | 11.11 KB/s · peak 1.82 MB/s | 66.63 MB/s · peak 161.48 MB/s |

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
| 平均 TPS（窗口 · 驱动计数，含失败） | 38176.3 |
| 峰值 TPS（窗口 max · 含失败） | 47490.2 |
| 最低 TPS（窗口 min · 含失败） | 28644.5 |
| 采样点数 | 699 |
| 驱动 Total Ops | 134281611 |
| 驱动 Total errors | 0 |
| 驱动末次 TPS（快照） | 35783.3 |

## 7. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 7.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 37652.9 | 60623.6 | 16441.2 |
| SELECT ops / s | 13095.7 | 21092.9 | 5734.6 |
| INSERT ops / s | 9824.2 | 15823.6 | 4279.6 |
| UPDATE ops / s | 9821.7 | 15844.1 | 4292.0 |
| DELETE ops / s | 4911.3 | 7862.9 | 2135.0 |

![SQL ops / s](./sql_ops.png)

### 7.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位按峰值自动换算。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 1.67 MB/s | 2.68 MB/s | 731.6 KB/s |
| Bytes Out | 212.1 KB/s | 1.60 MB/s | 90.9 KB/s |

![SQL Byte Traffic](./sql_bytes.png)

### 7.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 74.4 | 325.0 | 38.0 |

![客户端延迟 SQL Max](./sql_latency.png)

### 7.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| INSERT | 43494211 | 0 | 3.0 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| SELECT | 7253414 | 0 | 0.6 | 0.2 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 7253987 | 0 | 0.6 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 7255997 | 0 | 0.6 | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| DELETE | 21763425 | 0 | 0.5 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| UPDATE | 21759210 | 0 | 0.5 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| SELECT | 21756813 | 0 | 0.5 | 0.2 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 21759441 | 0 | 0.5 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 14509006 | 0 | 0.4 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

## 8. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-09-20 17:09:26 +0800 | 已创建 | experiment created |
| 2026-09-20 17:09:26 +0800 | 准备中 | driver.prepare() |
| 2026-09-20 17:09:31 +0800 | 准备中 | host metrics collector started on 1 node(s) |
| 2026-09-20 17:09:31 +0800 | 预热 | starting load + governor |
| 2026-09-20 17:09:51 +0800 | 发压运行 | baseline window |
| 2026-09-20 18:07:39 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-09-20 18:08:09 +0800 | 已完成 | experiment completed |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`
- UI build：`0.1.0-SNAPSHOT built 2026-09-18T06:00:41Z`
- standalone_ui：`True`

---

*由 habench-ha-report / generate_ha_report.py 自动生成。*
