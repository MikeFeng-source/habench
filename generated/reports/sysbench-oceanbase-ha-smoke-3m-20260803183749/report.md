# HABenchmark 稳态/HA 实验报告：sysbench-oceanbase-ha-smoke-3m

- **生成时间**：2026-08-03 18:42:15 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-oceanbase-ha-smoke-3m-20260803183749`
- **驱动**：sysbench
- **报告模板**：稳态/HA 测试（steady）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过**
- **说明**：实验完成且一致性校验通过。

> **指标口径（硬约束）**
>
> - **一致性 / RPO**：本报告中的「一致性验证」指**插入会计 / 行数对账（RPO）**，**不是** Jepsen 式事务线性一致性或隔离级别正确性。
> - **高可用（HA）**：正式 HA / RTO 对比**仅针对分布式数据库**；单机库不纳入正式 HA 报告矩阵。
> - **TSBS**：正式时序对比**仅针对时序数据库产品**；纯关系库不进入 TSBS 正式对比套件。
> - 规则源：`config/db-capabilities.yaml`。

> **看图请打开同目录 [`report.html`](report.html)**（浏览器打开）。 Cursor / VS Code 的 Markdown 预览默认禁用 `data:` 图片，外链也常不渲染。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

文件：[`report_tps.png`](./report_tps.png) · 竖虚线为 inject / recover。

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
| 发压并发 | sysbench threads=4 |
| 连接分配说明 | 发压并发合计 4，下表按节点均分。 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | db-n1 | root@sys | 10.110.105.75:2881 | 2 |
| 2 | db-n2 | root@sys | 10.110.105.76:2881 | 1 |
| 3 | db-n3 | root@sys | 10.110.105.77:2881 | 1 |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 驱动 / 场景 | sysbench |
| 测试类型 | 稳态测试（限速）· steady |
| Chaos / HA | 启用 |
| Insert HA 对账 | 是 |
| 限制 TPS（governor） | 100 |
| 发压线程数（连接数） | 4 |
| 表数 / 表前缀 | 4 / sbtest |
| 每表初始行数 | 10000 |
| recreateSchema | 是 |
| 负载混合 | insert-only |
| mix 权重 | insert=100 |
| 阶段时长 | load=180s · warmup=30s · run=0s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 17.2 s（含建表/灌数） |
| 初始化数据量 | 4 表 × 10000 行/表 ≈ **40,000** 行（schema 灌数） |
| 是否建表/灌数 | recreateSchema=true |

## 3. 启动 / 重启命令

### 节点 `10.110.105.75`

**重启 / recoverCommand**：

```bash
bash /data/fyx/habenchmark/oceanbase-recover.sh
```

### 节点 `10.110.105.76`

**重启 / recoverCommand**：

```bash
bash /data/fyx/habenchmark/oceanbase-recover.sh
```

### 节点 `10.110.105.77`

**重启 / recoverCommand**：

```bash
bash /data/fyx/habenchmark/oceanbase-recover.sh
```

## 4. 数据库节点硬件配置

未提供硬件信息。可用 `--meta` 指定，或加 `--collect-hw` 经 SSH 采集（需 YAML 中的 sshUser/sshPort/节点）。

## 5. 主机资源使用（压测过程）

无主机资源时序。开启 `experiment.report.collectHostMetrics: true` （上传脚本 → 远端落盘 → 结束后取回）。

## 6. 数据目录占用与压缩比

无 `datadir_size.json`。开启 `collectHostMetrics` 后由远端脚本在 start/stop 时 `du` 汇总。

## 7. 关键指标

### 7.1 业务 RTO vs 节点重启

- **业务 RTO**：inject → 发压端 TPS 回到稳态带（最差一轮）。当前实现**不会**在 inject 后主动 soft-reconnect，需等 sticky 连接报错（可接近 `socketTimeout`），因此可能偏大、偏抖；**RTO=0 不代表没杀过机**（无 TPS 跌落或发压已挂时会出现）。
- **节点重启耗时**：`recoverCommand` 开始 → 进程/端口存活检查通过。与业务 RTO 独立；杀过机但业务 RTO=0 时仍应看此项。

| 指标 | 值 |
| --- | --- |
| 稳态 TPS（RTO 基线） | 97.9 |
| 业务 RTO（最差） | 0 ms |
| 节点重启耗时（最差） | 3.3 s |
| 故障注入时刻 | 2026-08-03 18:39:55 +0800 |
| 业务恢复时刻 | 2026-08-03 18:39:55 +0800 |
| 各轮业务 RTO (ms) | 0 |
| 各轮节点重启 (ms) | 3337 |
| 注意 | 业务 RTO=0 但时间线/标记显示有故障注入：请结合节点重启耗时与 TPS 图判断，勿解读为「未发生切换」。 |

### 7.2 RPO / 对账

Insert/Accounting HA（**per-fault 窗口**）：每轮 inject 前开短窗口（baseline + 记账清零），节点恢复并 settle 后关窗对账；**RPO（缺失行）** = 各轮 `max(0, baseline+accounted − post)` 的**最差**；**accounted inserts** = 各轮短窗口记账之和（非整场发压）。避免整场数小时相对时间漂移。

| 指标 | 值 |
| --- | --- |
| RPO 窗口策略 | per-fault |
| RPO（缺失行 / 请求落差） | 0 |
| 行差绝对值 | 0 |
| Accounted inserts（客户端记账） | 12865 |
| 各轮 RPO 缺失行 | 0 |
| 一致性校验 | 通过 |
| Insert HA 对账 | 是 |
| Chaos | 启用 |

各轮 per-fault 对账明细：

| 轮次 | baseline | accounted | post | missing | absΔ |
| --- | --- | --- | --- | --- | --- |
| 1 | 50119 | 12865 | 62984 | 0 | 0 |

### 7.3 发压侧快照

| 指标 | 值 |
| --- | --- |
| 窗口 TPS 时序 | avg=92.8 min=84.3 max=98.9 (n=22) |

## 8. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 8.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

未拉取到 ops 时序。

### 8.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位 B/s。

未拉取到 byte traffic 时序。

### 8.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

未拉取到 latency 时序。

### 8.4 语句统计（Top by 平均延迟）

无语句快照。可能原因：实验结束时 `/api/driver/statements` 为空，或未写出同目录 `statements.json`。请确认 Console JAR 已包含完成后保留 ingest 语句行的修复，并在结束后立即生成报告。

## 9. Chaos

| 项 | 值 |
| --- | --- |
| 模式 | chaosblade |
| 场景 | kill-db-process |
| 目标主机 | — |
| UID | ssh-inject-19fc7357a0d |
| 已销毁 | 是 |
| 命令 | `[root@10.110.105.75] ssh-inject: bash /data/fyx/habenchmark/oceanbase-inject.sh` |
| 注入消息 | chaosblade uid=ssh-inject-19fc7357a0d |
| 周期间隔 (s) | 60 |

## 10. Insert HA 对账

期望行数 = baseline + accounted_inserts；delta = actual − expected。

| 表 | Baseline | 记账 INSERT | 期望 | 实际 Post | Δ |
| --- | --- | --- | --- | --- | --- |
| fault-cycle-1 | 50119 | 12865 | 62984 | 62984 | 0 |

**校验消息**：per-fault RPO verify passed (1 cycle(s))

## 11. 实验时间线

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-08-03 18:37:49 +0800 | 已创建 | experiment created |
| 2026-08-03 18:37:49 +0800 | 准备中 | driver.prepare() |
| 2026-08-03 18:38:07 +0800 | 预热 | starting load + governor |
| 2026-08-03 18:38:37 +0800 | 稳态基线 | timed load steady window |
| 2026-08-03 18:38:37 +0800 | 稳态基线 | insert HA per-fault RPO (short window at each inject; skip full-run accounting) |
| 2026-08-03 18:38:55 +0800 | 稳态基线 | steady TPS baseline=97.9 |
| 2026-08-03 18:39:55 +0800 | 故障注入 | cycle 1: insert HA continuous load during fault (no pre-fault quiesce) |
| 2026-08-03 18:39:55 +0800 | 故障注入 | cycle 1: per-fault RPO window opened |
| 2026-08-03 18:39:55 +0800 | 故障注入 | cycle 1: wait 60s, injecting |
| 2026-08-03 18:39:58 +0800 | 故障注入 | cycle 1 fault injected scenario=kill-db-process chaosblade uid=ssh-inject-19fc7357a0d uid=ssh-inject-19fc7357a0d host=root@10.110.105.75 |
| 2026-08-03 18:39:58 +0800 | 恢复中 | cycle 1: measuring failover RTO (TPS recovery) |
| 2026-08-03 18:41:56 +0800 | 恢复中 | cycle 1 failover RTO=0ms (no TPS degradation within degradeDetectTimeoutSec) |
| 2026-08-03 18:41:56 +0800 | 恢复中 | cycle 1: recovering node after fault hold (deadline reached) |
| 2026-08-03 18:41:59 +0800 | 恢复中 | cycle 1 node restart duration=3337ms (recover→live) |
| 2026-08-03 18:42:15 +0800 | 恢复中 | cycle 1 per-fault RPO missing=0 absDelta=0 accounted=12865 |
| 2026-08-03 18:42:15 +0800 | 恢复后稳态 | chaos cycles complete (1 round(s)) |
| 2026-08-03 18:42:15 +0800 | 恢复后稳态 | per-fault RPO captured per cycle; skip full-run post snapshot |
| 2026-08-03 18:42:15 +0800 | 一致性验证（RPO 会计） | consistency + RPO/RTO |
| 2026-08-03 18:42:15 +0800 | 已完成 | experiment completed |

## 12. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`steady/ha`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
