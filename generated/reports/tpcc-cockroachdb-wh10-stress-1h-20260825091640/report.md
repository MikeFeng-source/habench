# HABenchmark 压力性能测试报告：tpcc-cockroachdb-wh10-stress-1h

- **生成时间**：2026-08-26 09:41:18 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`tpcc-cockroachdb-wh10-stress-1h-20260825091640`
- **压测场景**：TPC-C · 压力 · wh=10
- **run_id**：`tpcc-cockroachdb-wh10-stress-1h-20260825091640`
- **source_ref**：`/home/blackhole/project/go/src/github.com/benchmark/generated/compare/tpcc/tpcc-cockroachdb-wh10-stress-1h.yaml`
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过（TPS 303.6）**
- **说明**：不限速满速发压；结论须写明 TPS。本实验未启用一致性校验。

## 1. 发压时序图

未生成时序图（无 TPS 数据或 matplotlib 不可用）。

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | CockroachDB |
| 数据库版本 | — |
| 连接策略 | multi-host |
| JDBC URL | `jdbc:postgresql://10.110.105.75:26367,10.110.105.76:26368,10.110.105.77:26369/defaultdb?sslmode=disable&loadBalanceHosts=true&targetServerType=any&connectTimeout=2&loginTimeout=2&socketTimeout=30` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 3 |
| 连接地址（主机:端口） | 10.110.105.75:26367, 10.110.105.76:26368, 10.110.105.77:26369 |
| 发压并发 | — |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | cluster-n1 | root | 10.110.105.75:26367 | — |
| 2 | cluster-n2 | root | 10.110.105.76:26368 | — |
| 3 | cluster-n3 | root | 10.110.105.77:26369 | — |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 压测场景 | TPC-C · 压力 · wh=10 |
| 测试类型 | 压力测试（不限速，测极限吞吐） |
| 限速 | 关闭（无限流 / 满速发压） |
| propertiesFile | ../../generated/compare/tpcc/props.cockroachdb.wh10.stress |
| prepareSchema | 是 |
| warehouses | 10 |
| 阶段时长 | load=0s · warmup=120s · run=3450s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 13.77 min（含建表/灌数） |
| 初始化数据量 | **10** 仓（TPC-C warehouses） |
| 是否建表/灌数 | prepareSchema=true |

## 3. 数据库节点硬件配置

未采集节点硬件信息。

## 4. 主机资源使用（压测过程）

![CPU](./host_cpu.png)

![Memory](./host_mem.png)

![Disk IO](./host_disk_io.png)

| 主机 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- |
| server75 | 10.1 / 11.3 | 7.4 / 7.6 | 6.78 KB/s · peak 977.57 KB/s | 35.13 MB/s · peak 50.50 MB/s |
| server76 | 9.1 / 9.8 | 7.1 / 7.1 | 11.16 KB/s · peak 1.16 MB/s | 22.65 MB/s · peak 31.63 MB/s |
| worker77 | 10.2 / 11.6 | 6.3 / 6.3 | 7.07 KB/s · peak 1.06 MB/s | 28.27 MB/s · peak 56.27 MB/s |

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
| 窗口 TPS | 无时序数据 |
| 参考采样 TPS | 303.6 |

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
| 2026-08-25 17:16:40 +0800 | 已创建 | experiment created |
| 2026-08-25 17:16:40 +0800 | 准备中 | driver.prepare() |
| 2026-08-25 17:30:27 +0800 | 准备中 | host metrics collector started on 3 node(s) |
| 2026-08-25 17:30:27 +0800 | 预热 | starting load + governor |
| 2026-08-25 17:31:29 +0800 | 发压运行 | baseline window |
| 2026-08-25 18:29:17 +0800 | 发压运行 | chaos disabled, skipping fault phases |
| 2026-08-25 18:29:47 +0800 | 已完成 | experiment completed |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
