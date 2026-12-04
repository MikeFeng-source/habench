# Habench 压力性能测试报告：sysbench-yugabyte-stress-is80s20-128-2h

- **生成时间**：2026-09-21 10:39:57 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-yugabyte-stress-is80s20-128-2h-20260921003030`
- **压测场景**：Sysbench OLTP（mixed OLTP） · 压力
- **run_id**：`sysbench-yugabyte-stress-is80s20-128-2h-20260921003030`
- **source_ref**：`/data/fyx/habench/generated/compare/sysbench-stress/sysbench-yugabyte-stress-is80s20-128-2h.yaml`
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过（峰值 TPS 6141.0，平均 TPS 5611.3）**
- **说明**：不限速满速发压；结论须写明 TPS。本实验未启用一致性校验。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | YugabyteDB |
| 数据库版本 | — |
| 连接策略 | multi-host |
| JDBC URL | `jdbc:postgresql://10.110.105.75:5433,10.110.105.76:5433,10.110.105.77:5433/yugabyte?sslmode=disable&loadBalanceHosts=true&targetServerType=any&connectTimeout=10&loginTimeout=10&socketTimeout=120` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 3 |
| 连接地址（主机:端口） | 10.110.105.75:5433, 10.110.105.76:5433, 10.110.105.77:5433 |
| 发压并发 | 128 |
| 连接分配说明 | multi-host 负载均衡；发压并发合计 128，下表按节点均分（≈）。 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | cluster-n1 | yugabyte | 10.110.105.75:5433 | ≈43 |
| 2 | cluster-n2 | yugabyte | 10.110.105.76:5433 | ≈43 |
| 3 | cluster-n3 | yugabyte | 10.110.105.77:5433 | ≈42 |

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
| PREPARING 阶段耗时 | 40.7 s（含建表/灌数） |
| 初始化数据量 | 4 表 × 10000 行/表 ≈ **40,000** 行（schema 灌数） |
| 是否建表/灌数 | recreateSchema=true |

## 3. 数据库节点硬件配置

| 主机 | CPU | 内存 | 磁盘 | 内核 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 52Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST; | Linux 6.8.0-86-generic x86_64 |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 62Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4000NM000A-2HZ; sdd 447.1G rota=0 LOGICAL; | Linux 6.8.0-107-generic x86_64 |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 52Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGICAL; | Linux 6.8.0-100-generic x86_64 |

<details><summary>采集原文</summary>

**10.110.105.75**

```
CPU_COUNT=96
MODEL=Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz
MEM=755Gi total / 52Gi used
DISK=sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST;
UNAME=Linux 6.8.0-86-generic x86_64
```

**10.110.105.76**

```
CPU_COUNT=96
MODEL=Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz
MEM=755Gi total / 62Gi used
DISK=sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4000NM000A-2HZ; sdd 447.1G rota=0 LOGICAL;
UNAME=Linux 6.8.0-107-generic x86_64
```

**10.110.105.77**

```
CPU_COUNT=64
MODEL=Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz
MEM=754Gi total / 52Gi used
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
| server75 | 11.6 / 17.6 | 6.5 / 7.1 | 529.26 KB/s · peak 81.42 MB/s | 16.38 MB/s · peak 66.51 MB/s |
| server76 | 10.6 / 17.1 | 7.6 / 8.2 | 583.50 KB/s · peak 76.26 MB/s | 16.31 MB/s · peak 62.33 MB/s |
| worker77 | 10.6 / 20.7 | 6.5 / 7.0 | 395.40 KB/s · peak 58.28 MB/s | 17.01 MB/s · peak 61.65 MB/s |

## 5. 数据目录占用

- **数据路径**：`/data/fyx/ssd/yugabyte`
- **压缩算法（注册表）**：lz4, snappy, zlib
- **初始目录大小**（prepare/drop 之后）：19.06 GB
- **结束目录大小**：45.64 GB
- **目录增长**（结束 − 初始）：26.59 GB
- **压缩比**：不适用（当前负载为 `mixed OLTP`；非纯 insert 场景不计算压缩比，仅给出目录使用情况）

| 主机 | 初始目录 | 结束目录 | 目录增长 | 数据盘 |
| --- | --- | --- | --- | --- |
| server75 | 6.35 GB | 15.24 GB | 8.89 GB | sdc |
| server76 | 6.36 GB | 14.98 GB | 8.62 GB | dm-0 |
| worker77 | 6.34 GB | 15.42 GB | 9.08 GB | dm-1 |

## 6. 性能结果

| 指标 | 值 |
| --- | --- |
| 平均 TPS（窗口 · 驱动计数，含失败） | 5611.3 |
| 峰值 TPS（窗口 max · 含失败） | 6141.0 |
| 最低 TPS（窗口 min · 含失败） | 3583.9 |
| 采样点数 | 1419 |
| 驱动 Total Ops | 39967280 |
| 驱动 Total errors | 0 |
| 驱动末次 TPS（快照） | 5256.0 |

## 7. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 7.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 4788.9 | 6165.2 | 2504.9 |
| SELECT ops / s | 957.9 | 1261.1 | 495.1 |
| INSERT ops / s | 3831.0 | 4936.8 | 2009.8 |
| UPDATE ops / s | 0.0 | 0.0 | 0.0 |
| DELETE ops / s | 0.0 | 0.0 | 0.0 |

![SQL ops / s](./sql_ops.png)

### 7.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位按峰值自动换算。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 243.2 KB/s | 312.9 KB/s | 127.3 KB/s |
| Bytes Out | 145.5 KB/s | 190.4 KB/s | 75.5 KB/s |

![SQL Byte Traffic](./sql_bytes.png)

### 7.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 117.0 | 788.7 | 60.3 |

![客户端延迟 SQL Max](./sql_latency.png)

### 7.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| INSERT | 33242628 | 0 | 26.0 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| SELECT | 8311754 | 0 | 7.5 | 1.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 2 条归一化语句；上表展示延迟最高的 2 条。

## 8. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-09-21 08:30:30 +0800 | 已创建 | experiment created |
| 2026-09-21 08:30:30 +0800 | 准备中 | driver.prepare() |
| 2026-09-21 08:31:11 +0800 | 准备中 | host metrics collector started on 3 node(s) |
| 2026-09-21 08:31:11 +0800 | 预热 | starting load + governor |
| 2026-09-21 08:31:31 +0800 | 发压运行 | baseline window |
| 2026-09-21 10:29:19 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-09-21 10:29:49 +0800 | 已完成 | experiment completed |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`
- UI build：`0.1.0-SNAPSHOT built 2026-09-18T06:00:41Z`
- standalone_ui：`True`

---

*由 habench-ha-report / generate_ha_report.py 自动生成。*
