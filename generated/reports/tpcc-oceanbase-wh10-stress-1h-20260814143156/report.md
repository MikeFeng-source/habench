# HABenchmark 压力性能测试报告：tpcc-oceanbase-wh10-stress-1h

- **生成时间**：2026-08-14 15:31:39 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`tpcc-oceanbase-wh10-stress-1h-20260814143156`
- **压测场景**：TPC-C · 压力 · wh=10
- **run_id**：`tpcc-oceanbase-wh10-stress-1h-20260814143156`
- **source_ref**：`/home/blackhole/project/go/src/github.com/benchmark/generated/compare/tpcc/tpcc-oceanbase-wh10-stress-1h.yaml`
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过（峰值 TPS 83.6，平均 TPS 83.6）**
- **说明**：不限速满速发压；结论须写明 TPS。本实验未启用一致性校验。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

![tpmC 时序](./report_tpmc.png)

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
| 发压并发 | sutThreads=40 |
| 连接分配说明 | 发压并发合计 40，下表按节点均分。 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | db-n1 | root@sys | 10.110.105.75:2881 | 14 |
| 2 | db-n2 | root@sys | 10.110.105.76:2881 | 13 |
| 3 | db-n3 | root@sys | 10.110.105.77:2881 | 13 |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 压测场景 | TPC-C · 压力 · wh=10 |
| 测试类型 | 压力测试（不限速，测极限吞吐） |
| 限速 | 关闭（无限流 / 满速发压） |
| propertiesFile | ../../generated/compare/tpcc/props.oceanbase.wh10.stress |
| prepareSchema | 是 |
| warehouses | 10 |
| 阶段时长 | load=0s · warmup=120s · run=3450s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 989 ms（跳过灌数，仅检查已有 schema） |
| 初始化数据量 | **10** 仓（TPC-C warehouses） |
| 是否建表/灌数 | prepareSchema=true（已有数据，本次跳过灌数） |

## 3. 数据库节点硬件配置

| 主机 | CPU | 内存 | 磁盘 | 内核 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | ?C | — | — | — |
| 10.110.105.76 | ?C | — | — | — |
| 10.110.105.77 | ?C | — | — | — |

<details><summary>采集原文</summary>

**10.110.105.75**

```
(ssh exit 255: ssh: connect to host 10.110.105.75 port 22: Connection refused)
```

**10.110.105.76**

```
(ssh exit 255: ssh: connect to host 10.110.105.76 port 22: Connection refused)
```

**10.110.105.77**

```
(ssh exit 255: ssh: connect to host 10.110.105.77 port 22: Connection refused)
```

</details>

## 4. 主机资源使用（压测过程）

| 主机 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | — / — | — / — | — | — |

## 5. 数据目录占用

- **初始目录大小**（prepare/drop 之后）：0 B
- **结束目录大小**：0 B
- **目录增长**（结束 − 初始）：0 B
- **压缩比**：不适用（当前负载为 `non-insert`；非纯 insert 场景不计算压缩比，仅给出目录使用情况）

| 主机 | 初始目录 | 结束目录 | 目录增长 | 数据盘 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | 0 B | 0 B | 0 B | — |

## 6. 性能结果

| 指标 | 值 |
| --- | --- |
| 平均 TPS（窗口） | 83.6 |
| 峰值 TPS（窗口 max） | 83.6 |
| 最低 TPS（窗口 min） | 83.6 |
| 采样点数 | 14 |
| 平均 tpmC（窗口） | 2090.2 |
| 峰值 tpmC（窗口 max） | 2646.0 |
| 最低 tpmC（窗口 min） | 42.0 |
| 全程 Overall tpmC | 91.0 |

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
| 2026-08-14 14:31:56 +0800 | 已创建 | experiment created |
| 2026-08-14 14:31:56 +0800 | 准备中 | driver.prepare() |
| 2026-08-14 14:31:57 +0800 | 预热 | starting load + governor |
| 2026-08-14 14:32:59 +0800 | 发压运行 | baseline window |
| 2026-08-14 15:30:47 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-08-14 15:31:17 +0800 | 已完成 | experiment completed |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
