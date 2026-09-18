# HABenchmark 压力性能测试报告：sysbench-oceanbase-stress-mock-1m

- **生成时间**：2026-08-17 09:10:04 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-oceanbase-stress-mock-1m-20260817010834`
- **压测场景**：Sysbench OLTP（mixed OLTP） · 压力
- **run_id**：`sysbench-oceanbase-stress-mock-1m-20260817010834`
- **source_ref**：`/data/fyx/benchmark/generated/compare/a-mock/sysbench-oceanbase-stress-mock-1m.yaml`
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过（TPS 13228.2）**
- **说明**：不限速满速发压；结论须写明 TPS。本实验未启用一致性校验。

## 1. 发压时序图

未生成时序图（无 TPS 数据或 matplotlib 不可用）。

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | OceanBase |
| 数据库版本 | OceanBase 4.5.0.0 |
| 连接策略 | round-robin |
| JDBC URL | `jdbc:mysql://10.110.105.75:2881/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&cachePrepStmts=true&prepStmtCacheSize=256&prepStmtCacheSqlLimit=2048&rewriteBatchedStatements=true&useUnicode=true&characterEncoding=utf-8&connectTimeout=2000&socketTimeout=120000` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 3 |
| 连接地址（主机:端口） | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 |
| 发压并发 | sysbench threads=8 |
| 连接分配说明 | 发压并发合计 8，下表按节点均分。 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | db-n1 | root@sys | 10.110.105.75:2881 | 3 |
| 2 | db-n2 | root@sys | 10.110.105.76:2881 | 3 |
| 3 | db-n3 | root@sys | 10.110.105.77:2881 | 2 |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 压测场景 | Sysbench OLTP（mixed OLTP） · 压力 |
| 测试类型 | 压力测试（不限速，测极限吞吐） |
| 限速 | 关闭（无限流 / 满速发压） |
| 发压线程数（连接数） | 8 |
| 表数 / 表前缀 | 4 / sbtest |
| 每表初始行数 | 1000 |
| recreateSchema | 否 |
| 负载混合 | mixed OLTP |
| mix 权重 | point_select=10, simple_range=15, sum_range=5, order_range=5, distinct_range=5, index_update=15, non_index_update=15, delete=15, insert=15 |
| 阶段时长 | load=0s · warmup=10s · run=40s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 3.6 s（跳过灌数，仅检查已有 schema） |
| 初始化数据量 | 4 表 × 1000 行/表 ≈ **4,000** 行（schema 灌数） |
| 是否建表/灌数 | 否 / 跳过（已有数据） |

## 3. 数据库节点硬件配置

| 主机 | CPU | 内存 | 磁盘 | 内核 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 42Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST; | Linux 6.8.0-86-generic x86_64 |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 28Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4000NM000A-2HZ; sdd 447.1G rota=0 LOGICAL; | Linux 6.8.0-107-generic x86_64 |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 29Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGICAL; | Linux 6.8.0-100-generic x86_64 |

<details><summary>采集原文</summary>

**10.110.105.75**

```
CPU_COUNT=96
MODEL=Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz
MEM=755Gi total / 42Gi used
DISK=sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST;
UNAME=Linux 6.8.0-86-generic x86_64
```

**10.110.105.76**

```
CPU_COUNT=96
MODEL=Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz
MEM=755Gi total / 28Gi used
DISK=sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4000NM000A-2HZ; sdd 447.1G rota=0 LOGICAL;
UNAME=Linux 6.8.0-107-generic x86_64
```

**10.110.105.77**

```
CPU_COUNT=64
MODEL=Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz
MEM=754Gi total / 29Gi used
DISK=sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGICAL;
UNAME=Linux 6.8.0-100-generic x86_64
```

</details>

## 4. 主机资源使用（压测过程）

| 主机 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- |
| server75 | 2.7 / 3.0 | 5.7 / 5.8 | 161.93 KB/s · peak 653.24 KB/s | 5.15 MB/s · peak 19.08 MB/s |
| server76 | 6.4 / 7.1 | 3.8 / 3.9 | 1.01 MB/s · peak 5.27 MB/s | 5.86 MB/s · peak 21.28 MB/s |
| worker77 | 1.4 / 1.7 | 3.9 / 4.0 | 4.59 KB/s · peak 8.79 KB/s | 5.04 MB/s · peak 23.26 MB/s |

## 5. 数据目录占用

- **数据路径**：`/data/fyx/ssd/oceanbase/data/sstable`, `/data/fyx/ssd/oceanbase/data/slog`
- **压缩算法（注册表）**：lz4, zstd
- **初始目录大小**（prepare/drop 之后）：60.04 GB
- **结束目录大小**：60.04 GB
- **目录增长**（结束 − 初始）：48.00 KB
- **压缩比**：不适用（当前负载为 `mixed OLTP`；非纯 insert 场景不计算压缩比，仅给出目录使用情况）

| 主机 | 初始目录 | 结束目录 | 目录增长 | 数据盘 |
| --- | --- | --- | --- | --- |
| server75 | 20.02 GB | 20.02 GB | 16.00 KB | sdc |
| server76 | 20.01 GB | 20.01 GB | 32.00 KB | dm-0 |
| worker77 | 20.01 GB | 20.01 GB | 0 B | dm-1 |

> **OceanBase clog**：redo 预分配日志（非业务数据）；整树 `du` 会虚高。正式对比只看 `data/sstable` + `data/slog`。

## 6. 性能结果

| 指标 | 值 |
| --- | --- |
| 窗口 TPS | 无时序数据 |
| 全程 Overall tpmC | 1.0 |
| 参考采样 TPS | 13228.2 |

## 7. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

> **无发压端 SQL 时序**：依赖 Console `/api/ts/query`（`driver.sql.*`）或同目录 `driver_sql.json` sidecar。常见原因：① 实验时未启动 UI（`runUIServer.sh`）；② `HABENCHMARK_UI_INGEST=0` 关闭了推送；③ 离线 `--from-json` 重生成且无 sidecar。TPS 可从 `benchmark.log` 回填，但 SQL ops / 流量 / 延迟没有日志回退源。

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

无语句快照。可能原因：实验结束时 `/api/driver/statements` 为空，或未写出同目录 `statements.json`。请确认 Console JAR 已包含完成后保留 ingest 语句行的修复，并在结束后立即生成报告。

## 8. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-08-17 09:08:34 +0800 | 已创建 | experiment created |
| 2026-08-17 09:08:34 +0800 | 准备中 | driver.prepare() |
| 2026-08-17 09:08:37 +0800 | 准备中 | host metrics collector started on 3 node(s) |
| 2026-08-17 09:08:37 +0800 | 预热 | starting load + governor |
| 2026-08-17 09:08:47 +0800 | 发压运行 | baseline window |
| 2026-08-17 09:09:45 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-08-17 09:09:55 +0800 | 已完成 | experiment completed |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
