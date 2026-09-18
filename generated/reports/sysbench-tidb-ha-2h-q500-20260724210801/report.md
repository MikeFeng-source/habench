# HABenchmark 稳态/HA 实验报告：sysbench-tidb-ha-2h-q500

- **生成时间**：2026-07-24 23:08:53 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-tidb-ha-2h-q500-20260724210801`
- **驱动**：sysbench
- **报告模板**：稳态/HA 测试（steady）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过**
- **说明**：实验完成且一致性校验通过。

> **看图请打开同目录 [`report.html`](report.html)**（浏览器打开）。 Cursor / VS Code 的 Markdown 预览默认禁用 `data:` 图片，外链也常不渲染。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

文件：[`report_tps.png`](./report_tps.png) · 竖虚线为 inject / recover。

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | TiDB |
| 数据库版本 | — |
| 连接策略 | round-robin |
| JDBC URL | `jdbc:mysql://10.110.105.75:4000/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&cachePrepStmts=true&prepStmtCacheSize=256&prepStmtCacheSqlLimit=2048&rewriteBatchedStatements=true&tcpKeepAlive=true&connectTimeout=2000&socketTimeout=120000` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 端点数 | 3 |
| 连接地址（主机:端口） | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 |
| 发压并发 | sysbench threads=32 |

| # | 名称 | 角色 | 用户 | 主机:端口 | JDBC URL |
| --- | --- | --- | --- | --- | --- |
| 1 | db-n1 | primary | root | 10.110.105.75:4000 | `jdbc:mysql://10.110.105.75:4000/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&cachePrepStmts=true&prepStmtCacheSize=256&prepStmtCacheSqlLimit=2048&rewriteBatchedStatements=true&tcpKeepAlive=true&connectTimeout=2000&socketTimeout=120000` |
| 2 | db-n2 | replica | root | 10.110.105.76:4000 | `jdbc:mysql://10.110.105.76:4000/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&cachePrepStmts=true&prepStmtCacheSize=256&prepStmtCacheSqlLimit=2048&rewriteBatchedStatements=true&tcpKeepAlive=true&connectTimeout=2000&socketTimeout=120000` |
| 3 | db-n3 | replica | root | 10.110.105.77:4000 | `jdbc:mysql://10.110.105.77:4000/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&cachePrepStmts=true&prepStmtCacheSize=256&prepStmtCacheSqlLimit=2048&rewriteBatchedStatements=true&tcpKeepAlive=true&connectTimeout=2000&socketTimeout=120000` |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 驱动 / 场景 | sysbench |
| 测试类型 | 稳态测试（限速）· steady |
| Chaos / HA | 启用 |
| Insert HA 对账 | 是 |
| 限制 TPS（governor） | 500.0 |
| 发压线程数（连接数） | 32 |
| 表数 / 表前缀 | 4 / sbtest |
| 每表初始行数 | 10000 |
| recreateSchema | 是 |
| 负载混合 | insert-only |
| mix 权重 | insert=100 |
| 阶段时长 | load=7200s · warmup=120s · run=0s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 31.5 s（含建表/灌数） |
| 初始化数据量 | 4 表 × 10000 行/表 ≈ **40,000** 行（schema 灌数） |
| 是否建表/灌数 | recreateSchema=true |

## 3. 启动 / 重启命令

### 节点 `10.110.105.75`

**重启 / recoverCommand**：

```bash
bash /data/fyx/habenchmark/tidb-recover.sh
```

### 节点 `10.110.105.76`

**重启 / recoverCommand**：

```bash
bash /data/fyx/habenchmark/tidb-recover.sh
```

### 节点 `10.110.105.77`

**重启 / recoverCommand**：

```bash
bash /data/fyx/habenchmark/tidb-recover.sh
```

## 4. 数据库节点硬件配置

未提供硬件信息。可用 `--meta` 指定，或加 `--collect-hw` 经 SSH 采集（需 YAML 中的 sshUser/sshPort/节点）。

## 5. 关键指标

### 5.1 业务 RTO vs 节点重启

- **业务 RTO**：inject → 发压端 TPS 回到稳态带（最差一轮）。当前实现**不会**在 inject 后主动 soft-reconnect，需等 sticky 连接报错（可接近 `socketTimeout`），因此可能偏大、偏抖；**RTO=0 不代表没杀过机**（无 TPS 跌落或发压已挂时会出现）。
- **节点重启耗时**：`recoverCommand` 开始 → 进程/端口存活检查通过。与业务 RTO 独立；杀过机但业务 RTO=0 时仍应看此项。

| 指标 | 值 |
| --- | --- |
| 稳态 TPS（RTO 基线） | 373.2 |
| 业务 RTO（最差） | 1.11 min |
| 节点重启耗时（最差） | 1.8 s |
| 故障注入时刻 | 2026-07-24 22:41:13 +0800 |
| 业务恢复时刻 | 2026-07-24 22:42:20 +0800 |
| 各轮业务 RTO (ms) | 61225, 66889 |
| 各轮节点重启 (ms) | 1832, 1588 |

### 5.2 RPO / 对账

Insert/Accounting HA（**per-fault 窗口**）：每轮 inject 前开短窗口（baseline + 记账清零），节点恢复并 settle 后关窗对账；**RPO（缺失行）** = 各轮 `max(0, baseline+accounted − post)` 的**最差**；**accounted inserts** = 各轮短窗口记账之和（非整场发压）。避免整场数小时相对时间漂移。

| 指标 | 值 |
| --- | --- |
| RPO 窗口策略 | per-fault |
| RPO（缺失行 / 请求落差） | 0 |
| 行差绝对值 | 0 |
| Accounted inserts（客户端记账） | 1679902 |
| 各轮 RPO 缺失行 | 0, 0 |
| 一致性校验 | 通过 |
| Insert HA 对账 | 是 |
| Chaos | 启用 |

各轮 per-fault 对账明细：

| 轮次 | baseline | accounted | post | missing | absΔ |
| --- | --- | --- | --- | --- | --- |
| 1 | 947212 | 858146 | 1805358 | 0 | 0 |
| 2 | 2696910 | 821756 | 3518666 | 0 | 0 |

### 5.3 发压侧快照

| 指标 | 值 |
| --- | --- |
| 驱动 Total Ops（快照） | 0 |
| 驱动 Total errors（快照） | 0 |
| 驱动末次 TPS（快照） | 0.0 |
| 窗口 TPS 时序 | avg=482.5 min=10.4 max=565.8 (n=1420) |

## 6. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 6.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 414.4 | 579.9 | 10.2 |
| SELECT ops / s | 0.0 | 0.0 | 0.0 |
| INSERT ops / s | 414.4 | 579.9 | 10.2 |
| UPDATE ops / s | 0.0 | 0.0 | 0.0 |
| DELETE ops / s | 0.0 | 0.0 | 0.0 |

![SQL ops / s](./sql_ops.png)

### 6.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位 B/s。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 22.8 KB/s | 31.9 KB/s | 563 B/s |
| Bytes Out | 3.3 KB/s | 4.6 KB/s | 82 B/s |

![SQL Byte Traffic](./sql_bytes.png)

### 6.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 146.3 | 5699.0 | 25.7 |

![客户端延迟 SQL Max](./sql_latency.png)

### 6.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| INSERT | 3478666 | 21 | 44.8 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |

共 1 条归一化语句；上表展示延迟最高的 1 条。

## 7. Chaos

| 项 | 值 |
| --- | --- |
| 模式 | chaosblade |
| 场景 | kill-db-process |
| 目标主机 | — |
| UID | ssh-inject-19f9492d475 |
| 已销毁 | 是 |
| 命令 | `[root@10.110.105.75] ssh-inject: bash /data/fyx/habenchmark/tidb-inject.sh` |
| 注入消息 | chaosblade uid=ssh-inject-19f9492d475 |
| 周期间隔 (s) | 1800 |

## 8. Insert HA 对账

期望行数 = baseline + accounted_inserts；delta = actual − expected。

| 表 | Baseline | 记账 INSERT | 期望 | 实际 Post | Δ |
| --- | --- | --- | --- | --- | --- |
| fault-cycle-1 | 947212 | 858146 | 1805358 | 1805358 | 0 |
| fault-cycle-2 | 2696910 | 821756 | 3518666 | 3518666 | 0 |

**校验消息**：per-fault RPO verify passed (2 cycle(s))

## 9. 实验时间线

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-07-24 21:08:01 +0800 | 已创建 | experiment created |
| 2026-07-24 21:08:01 +0800 | 准备中 | driver.prepare() |
| 2026-07-24 21:08:33 +0800 | 预热 | starting load + governor |
| 2026-07-24 21:10:33 +0800 | 稳态基线 | timed load steady window |
| 2026-07-24 21:10:33 +0800 | 稳态基线 | insert HA per-fault RPO (short window at each inject; skip full-run accounting) |
| 2026-07-24 21:10:51 +0800 | 稳态基线 | steady TPS baseline=373.2 |
| 2026-07-24 21:40:51 +0800 | 故障注入 | cycle 1: insert HA continuous load during fault (no pre-fault quiesce) |
| 2026-07-24 21:40:52 +0800 | 故障注入 | cycle 1: per-fault RPO window opened |
| 2026-07-24 21:40:52 +0800 | 故障注入 | cycle 1: wait 1800s, injecting |
| 2026-07-24 21:40:58 +0800 | 故障注入 | cycle 1 fault injected scenario=kill-db-process chaosblade uid=ssh-inject-19f945b962e uid=ssh-inject-19f945b962e host=root@10.110.105.76 |
| 2026-07-24 21:40:58 +0800 | 恢复中 | cycle 1: measuring failover RTO (TPS recovery) |
| 2026-07-24 21:41:54 +0800 | 恢复中 | cycle 1 failover RTO=61225ms (TPS recovered to steady band) |
| 2026-07-24 21:41:54 +0800 | 恢复中 | cycle 1: holding fault 1739s more (total 1800s down) before recover |
| 2026-07-24 22:10:52 +0800 | 恢复中 | cycle 1: recovering node after fault hold |
| 2026-07-24 22:10:54 +0800 | 恢复中 | cycle 1 node restart duration=1832ms (recover→live) |
| 2026-07-24 22:11:11 +0800 | 恢复中 | cycle 1 per-fault RPO missing=0 absDelta=0 accounted=858146 |
| 2026-07-24 22:41:11 +0800 | 故障注入 | cycle 2: insert HA continuous load during fault (no pre-fault quiesce) |
| 2026-07-24 22:41:13 +0800 | 故障注入 | cycle 2: per-fault RPO window opened |
| 2026-07-24 22:41:13 +0800 | 故障注入 | cycle 2: wait 1800s, injecting |
| 2026-07-24 22:41:18 +0800 | 故障注入 | cycle 2 fault injected scenario=kill-db-process chaosblade uid=ssh-inject-19f9492d475 uid=ssh-inject-19f9492d475 host=root@10.110.105.75 |
| 2026-07-24 22:41:18 +0800 | 恢复中 | cycle 2: measuring failover RTO (TPS recovery) |
| 2026-07-24 22:42:20 +0800 | 恢复中 | cycle 2 failover RTO=66889ms (TPS recovered to steady band) |
| 2026-07-24 22:42:20 +0800 | 恢复中 | cycle 2: holding fault 1573s more (total 1800s down) before recover |
| 2026-07-24 23:08:33 +0800 | 恢复中 | cycle 2: recovering node after fault hold (deadline reached) |
| 2026-07-24 23:08:35 +0800 | 恢复中 | cycle 2 node restart duration=1588ms (recover→live) |
| 2026-07-24 23:08:52 +0800 | 恢复中 | cycle 2 per-fault RPO missing=0 absDelta=0 accounted=821756 |
| 2026-07-24 23:08:52 +0800 | 恢复后稳态 | chaos cycles complete (2 round(s)) |
| 2026-07-24 23:08:52 +0800 | 恢复后稳态 | per-fault RPO captured per cycle; skip full-run post snapshot |
| 2026-07-24 23:08:52 +0800 | 一致性验证 | consistency + RPO/RTO |
| 2026-07-24 23:08:52 +0800 | 已完成 | experiment completed |

## 10. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`steady/ha`
- UI build：`0.1.0-SNAPSHOT built 2026-07-24T01:26:55Z`
- standalone_ui：`True`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
