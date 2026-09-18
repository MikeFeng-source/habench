# HABenchmark 压力性能测试报告：host-metrics-smoke

- **生成时间**：2026-08-03 18:39:43 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`host-metrics-smoke`
- **驱动**：sysbench
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**压力测试已完成（无 TPS 窗口统计）**
- **说明**：不限速满速发压结果；结论以吞吐指标为准（不做通过/不通过判定）。本实验未启用一致性校验。

> **指标口径（硬约束）**
>
> - **一致性 / RPO**：本报告中的「一致性验证」指**插入会计 / 行数对账（RPO）**，**不是** Jepsen 式事务线性一致性或隔离级别正确性。
> - **高可用（HA）**：正式 HA / RTO 对比**仅针对分布式数据库**；单机库不纳入正式 HA 报告矩阵。
> - **TSBS**：正式时序对比**仅针对时序数据库产品**；纯关系库不进入 TSBS 正式对比套件。
> - 规则源：`config/db-capabilities.yaml`。

> **看图请打开同目录 [`report.html`](report.html)**（浏览器打开）。 Cursor / VS Code 的 Markdown 预览默认禁用 `data:` 图片，外链也常不渲染。

## 1. 发压时序图

未生成时序图（无 TPS 数据或 matplotlib 不可用）。

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | KaiwuDB |
| 数据库版本 | — |
| 连接策略 | — |
| JDBC URL | `jdbc:postgresql://10.110.105.75:26267/defaultdb` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 1 |
| 连接地址（主机:端口） | 10.110.105.75:26267 |
| 发压并发 | — |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | — | — | 10.110.105.75:26267 | — |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 驱动 / 场景 | sysbench |
| 测试类型 | 压力测试（不限速，测极限吞吐） |
| 发压线程数（连接数） | — |
| 表数 / 表前缀 | — / sbtest |
| 每表初始行数 | — |
| recreateSchema | 否 |
| 负载混合 | — |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | — |
| 初始化数据量 | — |
| 是否建表/灌数 | 否 / 跳过（已有数据） |

## 3. 数据库节点硬件配置

未提供硬件信息。可用 `--meta` 指定，或加 `--collect-hw` 经 SSH 采集（需 YAML 中的 sshUser/sshPort/节点）。

## 4. 主机资源使用（压测过程）

远端节点本地采样（上传 `host_metrics_collector.sh`，压测中不反复 SSH；结束后取回 `metrics.csv`）。

![CPU](./host_cpu.png)

![Memory](./host_mem.png)

![Disk IO](./host_disk_io.png)

| 主机 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- |
| blackhole-desktop | 59.6 / 59.6 | 30.1 / 30.1 | 0 B/s · peak 0 B/s | 2.57 MB/s · peak 2.57 MB/s |

## 5. 数据目录占用与压缩比

- **数据路径**：`/tmp`
- **压缩算法（注册表）**：snappy
- **集群目录 before / after**：1000 B → 4.88 KB（增长 3.91 KB）
- **逻辑数据量**：19.53 KB
- **压缩比**（logical / physical_after）：**4.000**

| 主机 | 目录 before | 目录 after | 增长 | 数据盘设备 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | 1000 B | 4.88 KB | 3.91 KB | sda |

## 6. 性能结果

压力测试关注满速发压下的吞吐与错误；**不以「稳态 TPS 基线」或 RTO/RPO 作为本报告核心指标**。 TPC-C 场景另报 **tpmC（= NOPM，New-Order/分钟）**。

| 指标 | 值 |
| --- | --- |
| 窗口 TPS | 无时序数据 |

## 7. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 7.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

未拉取到 ops 时序。

### 7.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位 B/s。

未拉取到 byte traffic 时序。

### 7.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

未拉取到 latency 时序。

### 7.4 语句统计（Top by 平均延迟）

无语句快照。可能原因：实验结束时 `/api/driver/statements` 为空，或未写出同目录 `statements.json`。请确认 Console JAR 已包含完成后保留 ingest 语句行的修复，并在结束后立即生成报告。

## 8. 实验时间线

压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| — | — | — |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`stress`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
