# Habench 压力性能测试报告：tsbs-kaiwudb-scenario-1-write

- **生成时间**：2026-09-28 15:16:57 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`tsbs-kaiwudb-scenario-1-write-20260928065947`
- **压测场景**：TSBS 时序写入（cpu-only）· 压力
- **run_id**：`tsbs-kaiwudb-scenario-1-write-20260928065947`
- **source_ref**：`/data/fyx/habench/generated/compare/tsbs-scenarios/tsbs-kaiwudb-scenario-1-write.yaml`
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过（峰值 TPS 18187.3，平均 TPS 17634.1）**
- **说明**：不限速满速发压；结论须写明 TPS。本实验未启用一致性校验。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | KaiwuDB |
| 数据库版本 | — |
| 连接策略 | multi-host |
| JDBC URL | `jdbc:postgresql://10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269/defaultdb?sslmode=disable&loadBalanceHosts=true&targetServerType=any&connectTimeout=2&loginTimeout=2&socketTimeout=30` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 3 |
| 连接地址（主机:端口） | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 |
| 发压并发 | 10 |
| 连接分配说明 | multi-host 负载均衡；发压并发合计 10，下表按节点均分（≈）。 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | db-n1-n1 | root | 10.110.105.75:26267 | ≈4 |
| 2 | db-n1-n2 | root | 10.110.105.76:26268 | ≈3 |
| 3 | db-n1-n3 | root | 10.110.105.77:26269 | ≈3 |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 压测场景 | TSBS 时序写入（cpu-only）· 压力 |
| 测试类型 | 压力测试（不限速，测极限吞吐） |
| 限速 | 关闭（无限流 / 满速发压） |
| 发压 workers | 10 |
| TSBS target | kaiwudb2.0 |
| useCase | cpu-only |
| runQueries | 否 |
| 阶段时长 | load=0s · warmup=60s · run=300s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 22.0 s（跳过灌数） |
| 初始化数据量 | scale=100 · 时间窗 2016-01-01T00:00:00Z → 2016-02-01T00:00:00Z · generate_data=True |
| 是否建表/灌数 | 否 / 跳过（已有数据） |

## 3. 数据库节点硬件配置

| 主机 | CPU | 内存 | 磁盘 | 内核 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 183Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST; | Linux 6.8.0-86-generic x86_64 |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 56Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4000NM000A-2HZ; sdd 447.1G rota=0 LOGICAL; | Linux 6.8.0-107-generic x86_64 |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 436Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGICAL; | Linux 6.8.0-100-generic x86_64 |

<details><summary>采集原文</summary>

**10.110.105.75**

```
CPU_COUNT=96
MODEL=Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz
MEM=755Gi total / 183Gi used
DISK=sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST;
UNAME=Linux 6.8.0-86-generic x86_64
```

**10.110.105.76**

```
CPU_COUNT=96
MODEL=Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz
MEM=755Gi total / 56Gi used
DISK=sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4000NM000A-2HZ; sdd 447.1G rota=0 LOGICAL;
UNAME=Linux 6.8.0-107-generic x86_64
```

**10.110.105.77**

```
CPU_COUNT=64
MODEL=Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz
MEM=754Gi total / 436Gi used
DISK=sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGICAL;
UNAME=Linux 6.8.0-100-generic x86_64
```

</details>

## 4. 主机资源使用（压测过程）

![CPU](./host_cpu.png)

![Memory](./host_mem.png)

![Disk IO](./host_disk_io.png)

| 主机 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- |
| server75 | 3.5 / 5.5 | 23.0 / 24.3 | 3.99 KB/s · peak 3.99 KB/s | 6.57 MB/s · peak 18.21 MB/s |
| server76 | 1.5 / 2.2 | 7.4 / 7.5 | 4.84 KB/s · peak 6.38 KB/s | 6.34 MB/s · peak 14.39 MB/s |
| worker77 | 3.6 / 4.6 | 57.9 / 57.9 | 3.99 KB/s · peak 4.00 KB/s | 6.52 MB/s · peak 25.80 MB/s |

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
| 平均 TPS（窗口 · 驱动计数，含失败） | 17634.1 |
| 峰值 TPS（窗口 max · 含失败） | 18187.3 |
| 最低 TPS（窗口 min · 含失败） | 12145.3 |
| 采样点数 | 43 |
| 驱动 Total Ops | 6876000 |
| 驱动 Total errors | 0 |
| 驱动末次 TPS（快照） | 17998.2 |

## 7. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 7.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 136.7 | 181.8 | 86.8 |
| SELECT ops / s | 0.0 | 0.0 | 0.0 |
| INSERT ops / s | 136.7 | 181.8 | 86.8 |
| UPDATE ops / s | 0.0 | 0.0 | 0.0 |
| DELETE ops / s | 0.0 | 0.0 | 0.0 |

![SQL ops / s](./sql_ops.png)

### 7.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位按峰值自动换算。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 774.1 KB/s | 1.03 MB/s | 486.4 KB/s |
| Bytes Out | 0 B/s | 0 B/s | 0 B/s |

![SQL Byte Traffic](./sql_bytes.png)

### 7.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 83.4 | 1757.0 | 6.5 |

![客户端延迟 SQL Max](./sql_latency.png)

### 7.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| INSERT | 1 | 0 | 1757.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 507.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 498.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 226.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 219.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 172.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 169.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 157.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 134.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 119.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 95.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 93.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 88.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 88.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 86.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 86.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 85.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 83.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 81.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 80.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 79.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 78.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 77.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 76.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 74.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 74.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 72.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 71.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 70.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |
| INSERT | 1 | 0 | 67.0 | 100.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usa...` |

共 118031 条归一化语句；上表展示延迟最高的 30 条。

## 8. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-09-28 14:59:47 +0800 | 已创建 | experiment created |
| 2026-09-28 14:59:47 +0800 | 准备中 | driver.prepare() |
| 2026-09-28 15:00:09 +0800 | 准备中 | host metrics collector started on 3 node(s) |
| 2026-09-28 15:00:09 +0800 | 预热 | starting load + governor |
| 2026-09-28 15:01:09 +0800 | 发压运行 | baseline window |
| 2026-09-28 15:06:27 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-09-28 15:06:57 +0800 | 已完成 | experiment completed |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`
- UI build：`0.1.0-SNAPSHOT built 2026-09-18T06:00:41Z`
- standalone_ui：`True`

---

*由 habench-ha-report / generate_ha_report.py 自动生成。*
