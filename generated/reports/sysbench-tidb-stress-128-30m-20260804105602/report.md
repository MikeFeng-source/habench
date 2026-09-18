# HABenchmark 压力性能测试报告：sysbench-tidb-stress-128-30m

- **生成时间**：2026-08-04 11:27:53 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-tidb-stress-128-30m-20260804105602`
- **驱动**：sysbench
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**峰值 TPS 2624.5 · 平均 TPS 958.2**
- **说明**：不限速满速发压结果；结论以吞吐指标为准（不做通过/不通过判定）。本实验未启用一致性校验。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | TiDB |
| 数据库版本 | TiDB-v8.5.0 |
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
| mix 权重 | point_select=10, simple_range=15, sum_range=5, order_range=5, distinct_range=5, index_update=15, non_index_update=15, delete=15, insert=15 |
| 阶段时长 | load=0s · warmup=120s · run=1650s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 48.1 s（含建表/灌数） |
| 初始化数据量 | 4 表 × 10000 行/表 ≈ **40,000** 行（schema 灌数） |
| 是否建表/灌数 | recreateSchema=true |

## 3. 数据库节点硬件配置

| 主机 | CPU | 内存 | 磁盘 | 内核 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 37Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST; | Linux 6.8.0-86-generic x86_64 |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 19Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4000NM000A-2HZ; sdd 447.1G rota=0 LOGICAL; | Linux 6.8.0-107-generic x86_64 |
| 10.110.105.77 | ?C | — | — | — |

<details><summary>采集原文</summary>

**10.110.105.75**

```
CPU_COUNT=96
MODEL=Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz
MEM=755Gi total / 37Gi used
DISK=sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST;
UNAME=Linux 6.8.0-86-generic x86_64
```

**10.110.105.76**

```
CPU_COUNT=96
MODEL=Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz
MEM=755Gi total / 19Gi used
DISK=sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4000NM000A-2HZ; sdd 447.1G rota=0 LOGICAL;
UNAME=Linux 6.8.0-107-generic x86_64
```

**10.110.105.77**

```
(ssh failed: Command '['ssh', '-o', 'BatchMode=yes', '-o', 'StrictHostKeyChecking=no', '-o', 'ConnectTimeout=20', '-p', '2233', 'root@10.110.105.77', 'export LANG=C LC_ALL=C; echo CPU_COUNT=$(nproc 2>/dev/null || echo \'?\'); echo MODEL=$(lscpu 2>/dev/null | awk -F: \'/Model name/ {gsub(/^[ \\t]+/,"",$2); print $2; exit}\' || echo \'?\'); echo MEM=$(free -h 2>/dev/null | awk \'/^Mem:/ {print $2" total / "$3" used"}\' || echo \'?\'); echo DISK=$(lsblk -d -o NAME,SIZE,TYPE,ROTA,MODEL 2>/dev/null | awk \'NR>1 && $3=="disk" {printf "%s %s rota=%s %s; ", $1,$2,$4,$5}\' || echo \'?\'); echo UNAME=$(uname -srm 2>/dev/null || echo \'?\')']' timed out after 25 seconds)
```

</details>

## 4. 主机资源使用（压测过程）

![CPU](./host_cpu.png)

![Memory](./host_mem.png)

![Disk IO](./host_disk_io.png)

| 主机 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- |
| server75 | 2.8 / 4.7 | 4.8 / 5.2 | 0 B/s · peak 0 B/s | 238.08 KB/s · peak 1.48 MB/s |
| server76 | 2.0 / 3.4 | 2.6 / 2.6 | 4.02 KB/s · peak 8.78 KB/s | 3.62 MB/s · peak 27.14 MB/s |
| worker77 | 1.5 / 3.3 | 2.6 / 2.7 | 3.99 KB/s · peak 4.00 KB/s | 3.63 MB/s · peak 20.97 MB/s |

## 5. 数据目录占用

- **数据路径**：`/data/fyx/ssd/tidb`
- **压缩算法（注册表）**：lz4, zstd, snappy
- **初始目录大小**（prepare/drop 之后）：0 B
- **结束目录大小**：0 B
- **目录增长**（结束 − 初始）：0 B
- **压缩比**：不适用（当前负载为 `mixed OLTP`；非纯 insert 场景不计算压缩比，仅给出目录使用情况）

| 主机 | 初始目录 | 结束目录 | 目录增长 | 数据盘 |
| --- | --- | --- | --- | --- |
| server75 | 0 B | 0 B | 0 B | sda |
| server76 | 0 B | 0 B | 0 B | sda |
| worker77 | 0 B | 0 B | 0 B | sda |

## 6. 性能结果

| 指标 | 值 |
| --- | --- |
| 平均 TPS（窗口） | 958.2 |
| 峰值 TPS（窗口 max） | 2624.5 |
| 最低 TPS（窗口 min） | 11.6 |
| 采样点数 | 339 |
| 驱动 Total Ops | 1665734 |
| 驱动 Total errors | 0 |
| 驱动末次 TPS（快照） | 69.5 |

## 7. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 7.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 931.0 | 3198.6 | 9.4 |
| SELECT ops / s | 330.5 | 1114.9 | 3.2 |
| INSERT ops / s | 228.9 | 843.8 | 2.8 |
| UPDATE ops / s | 247.2 | 815.0 | 2.0 |
| DELETE ops / s | 124.3 | 424.8 | 1.1 |

![SQL ops / s](./sql_ops.png)

### 7.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位按峰值自动换算。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 41.4 KB/s | 143.0 KB/s | 426 B/s |
| Bytes Out | 330.7 KB/s | 1.12 MB/s | 229 B/s |

![SQL Byte Traffic](./sql_bytes.png)

### 7.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 1382.6 | 17786.5 | 80.0 |

![客户端延迟 SQL Max](./sql_latency.png)

### 7.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 84227 | 0 | 153.7 | 15.9 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 249420 | 0 | 152.4 | 15.9 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 83682 | 0 | 123.1 | 1.2 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 249431 | 0 | 120.5 | 0.2 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 83010 | 0 | 120.3 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 462081 | 0 | 120.1 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| UPDATE | 249497 | 0 | 119.6 | 0.2 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| DELETE | 250994 | 0 | 119.4 | 0.2 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 166810 | 0 | 116.7 | 0.2 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

## 8. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-08-04 10:56:02 +0800 | 已创建 | experiment created |
| 2026-08-04 10:56:02 +0800 | 准备中 | driver.prepare() |
| 2026-08-04 10:56:50 +0800 | 准备中 | host metrics collector started on 3 node(s) |
| 2026-08-04 10:56:50 +0800 | 预热 | starting load + governor |
| 2026-08-04 10:57:10 +0800 | 发压运行 | baseline window |
| 2026-08-04 11:24:58 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-08-04 11:25:28 +0800 | 已完成 | experiment completed |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`
- UI build：`0.1.0-SNAPSHOT built 2026-08-04T01:25:14Z`
- standalone_ui：`True`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
