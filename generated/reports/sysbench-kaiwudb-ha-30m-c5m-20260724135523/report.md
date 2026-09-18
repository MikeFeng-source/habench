# HABenchmark 稳态/HA 实验报告：sysbench-kaiwudb-ha-30m-c5m

- **生成时间**：2026-07-24 14:26:35 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-kaiwudb-ha-30m-c5m-20260724135523`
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
| 数据库名称 | KaiwuDB |
| 数据库版本 | — |
| 连接策略 | multi-host |
| JDBC URL | `jdbc:postgresql://10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269/defaultdb?sslmode=disable&loadBalanceHosts=true&targetServerType=any&connectTimeout=2&loginTimeout=2&socketTimeout=30` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 端点数 | 1 |
| 连接地址（主机:端口） | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 |
| 发压并发 | sysbench threads=32 |

| # | 名称 | 角色 | 用户 | 主机:端口 | JDBC URL |
| --- | --- | --- | --- | --- | --- |
| 1 | cluster | primary | root | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | `jdbc:postgresql://10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269/defaultdb?sslmode=disable&loadBalanceHosts=true&targetServerType=any&connectTimeout=2&loginTimeout=2&socketTimeout=30` |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 驱动 / 场景 | sysbench |
| 测试类型 | 稳态测试（限速）· steady |
| Chaos / HA | 启用 |
| Insert HA 对账 | 是 |
| 限制 TPS（governor） | 200.0 |
| 发压线程数（连接数） | 32 |
| 表数 / 表前缀 | 4 / sbtest |
| 每表初始行数 | 10000 |
| recreateSchema | 是 |
| 负载混合 | insert-only |
| mix 权重 | insert=100 |
| 阶段时长 | load=1800s · warmup=120s · run=0s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 53.0 s（含建表/灌数） |
| 初始化数据量 | 4 表 × 10000 行/表 ≈ **40,000** 行（schema 灌数） |
| 是否建表/灌数 | recreateSchema=true |

## 3. 启动 / 重启命令

### 节点 `10.110.105.75`

**重启 / recoverCommand**：

```bash
bash /data/fyx/habenchmark/kaiwudb-recover.sh
```

### 节点 `10.110.105.76`

**重启 / recoverCommand**：

```bash
bash /data/fyx/habenchmark/kaiwudb-recover.sh
```

### 节点 `10.110.105.77`

**重启 / recoverCommand**：

```bash
bash /data/fyx/habenchmark/kaiwudb-recover.sh
```

## 4. 数据库节点硬件配置

未提供硬件信息。可用 `--meta` 指定，或加 `--collect-hw` 经 SSH 采集（需 YAML 中的 sshUser/sshPort/节点）。

## 5. 关键指标

### 5.1 业务 RTO vs 节点重启

- **业务 RTO**：inject → 发压端 TPS 回到稳态带（最差一轮）。当前实现**不会**在 inject 后主动 soft-reconnect，需等 sticky 连接报错（可接近 `socketTimeout`），因此可能偏大、偏抖；**RTO=0 不代表没杀过机**（无 TPS 跌落或发压已挂时会出现）。
- **节点重启耗时**：`recoverCommand` 开始 → 进程/端口存活检查通过。与业务 RTO 独立；杀过机但业务 RTO=0 时仍应看此项。

| 指标 | 值 |
| --- | --- |
| 稳态 TPS（RTO 基线） | 199.5 |
| 业务 RTO（最差） | 1.19 min |
| 节点重启耗时（最差） | 2.2 s |
| 故障注入时刻 | 2026-07-24 14:03:34 +0800 |
| 业务恢复时刻 | 2026-07-24 14:04:45 +0800 |
| 各轮业务 RTO (ms) | 71149, 62977, 68548 |
| 各轮节点重启 (ms) | 2229, 1920, 1796 |

### 5.2 RPO / 对账

Insert/Accounting HA（**per-fault 窗口**）：每轮 inject 前开短窗口（baseline + 记账清零），节点恢复并 settle 后关窗对账；**RPO（缺失行）** = 各轮 `max(0, baseline+accounted − post)` 的**最差**；**accounted inserts** = 各轮短窗口记账之和（非整场发压）。避免整场数小时相对时间漂移。

| 指标 | 值 |
| --- | --- |
| RPO 窗口策略 | per-fault |
| RPO（缺失行 / 请求落差） | 0 |
| 行差绝对值 | 0 |
| Accounted inserts（客户端记账） | 146794 |
| 各轮 RPO 缺失行 | 0, 0, 0 |
| 一致性校验 | 通过 |
| Insert HA 对账 | 是 |
| Chaos | 启用 |

各轮 per-fault 对账明细：

| 轮次 | baseline | accounted | post | missing | absΔ |
| --- | --- | --- | --- | --- | --- |
| 1 | 127198 | 59893 | 187091 | 0 | 0 |
| 2 | 247438 | 61708 | 309146 | 0 | 0 |
| 3 | 369507 | 25193 | 394700 | 0 | 0 |

### 5.3 发压侧快照

| 指标 | 值 |
| --- | --- |
| 驱动 Total Ops（快照） | 0 |
| 驱动 Total errors（快照） | 0 |
| 驱动末次 TPS（快照） | 0.0 |
| 窗口 TPS 时序 | avg=196.8 min=12.0 max=204.8 (n=339) |

## 6. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

### 6.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| SQL ops / s（合计） | 167.3 | 204.9 | 0.5 |
| SELECT ops / s | 0.0 | 0.0 | 0.0 |
| INSERT ops / s | 167.3 | 204.9 | 0.5 |
| UPDATE ops / s | 0.0 | 0.0 | 0.0 |
| DELETE ops / s | 0.0 | 0.0 | 0.0 |

![SQL ops / s](./sql_ops.png)

### 6.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位 B/s。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| Bytes In | 9.2 KB/s | 11.3 KB/s | 27 B/s |
| Bytes Out | 1.3 KB/s | 1.6 KB/s | 4 B/s |

![SQL Byte Traffic](./sql_bytes.png)

### 6.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

| 指标 | 平均 | 峰值 | 最低 |
| --- | --- | --- | --- |
| 客户端延迟 SQL Max (ms) | 48.4 | 3659.0 | 6.5 |

![客户端延迟 SQL Max](./sql_latency.png)

### 6.4 语句统计（Top by 平均延迟）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| INSERT | 354700 | 209 | 26.7 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |

共 1 条归一化语句；上表展示延迟最高的 1 条。

## 7. Chaos

| 项 | 值 |
| --- | --- |
| 模式 | chaosblade |
| 场景 | kill-db-process |
| 目标主机 | — |
| UID | 5385ae09176ae95c |
| 已销毁 | 是 |
| 命令 | `[root@10.110.105.77] blade create process kill --process kwbase --signal 9` |
| 注入消息 | chaosblade uid=5385ae09176ae95c |
| 周期间隔 (s) | 300 |

## 8. Insert HA 对账

期望行数 = baseline + accounted_inserts；delta = actual − expected。

| 表 | Baseline | 记账 INSERT | 期望 | 实际 Post | Δ |
| --- | --- | --- | --- | --- | --- |
| fault-cycle-1 | 127198 | 59893 | 187091 | 187091 | 0 |
| fault-cycle-2 | 247438 | 61708 | 309146 | 309146 | 0 |
| fault-cycle-3 | 369507 | 25193 | 394700 | 394700 | 0 |

**校验消息**：per-fault RPO verify passed (3 cycle(s))

## 9. 实验时间线

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-07-24 13:55:23 +0800 | 已创建 | experiment created |
| 2026-07-24 13:55:23 +0800 | 准备中 | driver.prepare() |
| 2026-07-24 13:56:16 +0800 | 预热 | starting load + governor |
| 2026-07-24 13:58:16 +0800 | 稳态基线 | timed load steady window |
| 2026-07-24 13:58:16 +0800 | 稳态基线 | insert HA per-fault RPO (short window at each inject; skip full-run accounting) |
| 2026-07-24 13:58:34 +0800 | 稳态基线 | steady TPS baseline=199.5 |
| 2026-07-24 14:03:34 +0800 | 故障注入 | cycle 1: insert HA continuous load during fault (no pre-fault quiesce) |
| 2026-07-24 14:03:34 +0800 | 故障注入 | cycle 1: per-fault RPO window opened |
| 2026-07-24 14:03:34 +0800 | 故障注入 | cycle 1: wait 300s, injecting |
| 2026-07-24 14:03:37 +0800 | 故障注入 | cycle 1 fault injected scenario=kill-db-process chaosblade uid=b33779e2fc70e323 uid=b33779e2fc70e323 host=root@10.110.105.76 |
| 2026-07-24 14:03:37 +0800 | 恢复中 | cycle 1: measuring failover RTO (TPS recovery) |
| 2026-07-24 14:04:45 +0800 | 恢复中 | cycle 1 failover RTO=71149ms (TPS recovered to steady band) |
| 2026-07-24 14:04:45 +0800 | 恢复中 | cycle 1: holding fault 229s more (total 300s down) before recover |
| 2026-07-24 14:08:34 +0800 | 恢复中 | cycle 1: recovering node after fault hold |
| 2026-07-24 14:08:36 +0800 | 恢复中 | cycle 1 node restart duration=2229ms (recover→live) |
| 2026-07-24 14:08:52 +0800 | 恢复中 | cycle 1 per-fault RPO missing=0 absDelta=0 accounted=59893 |
| 2026-07-24 14:13:52 +0800 | 故障注入 | cycle 2: insert HA continuous load during fault (no pre-fault quiesce) |
| 2026-07-24 14:13:52 +0800 | 故障注入 | cycle 2: per-fault RPO window opened |
| 2026-07-24 14:13:52 +0800 | 故障注入 | cycle 2: wait 300s, injecting |
| 2026-07-24 14:13:55 +0800 | 故障注入 | cycle 2 fault injected scenario=kill-db-process chaosblade uid=57f0723790282f3d uid=57f0723790282f3d host=root@10.110.105.75 |
| 2026-07-24 14:13:55 +0800 | 恢复中 | cycle 2: measuring failover RTO (TPS recovery) |
| 2026-07-24 14:14:55 +0800 | 恢复中 | cycle 2 failover RTO=62977ms (TPS recovered to steady band) |
| 2026-07-24 14:14:55 +0800 | 恢复中 | cycle 2: holding fault 238s more (total 300s down) before recover |
| 2026-07-24 14:18:52 +0800 | 恢复中 | cycle 2: recovering node after fault hold |
| 2026-07-24 14:18:54 +0800 | 恢复中 | cycle 2 node restart duration=1920ms (recover→live) |
| 2026-07-24 14:19:10 +0800 | 恢复中 | cycle 2 per-fault RPO missing=0 absDelta=0 accounted=61708 |
| 2026-07-24 14:24:10 +0800 | 故障注入 | cycle 3: insert HA continuous load during fault (no pre-fault quiesce) |
| 2026-07-24 14:24:10 +0800 | 故障注入 | cycle 3: per-fault RPO window opened |
| 2026-07-24 14:24:10 +0800 | 故障注入 | cycle 3: wait 300s, injecting |
| 2026-07-24 14:24:13 +0800 | 故障注入 | cycle 3 fault injected scenario=kill-db-process chaosblade uid=5385ae09176ae95c uid=5385ae09176ae95c host=root@10.110.105.77 |
| 2026-07-24 14:24:13 +0800 | 恢复中 | cycle 3: measuring failover RTO (TPS recovery) |
| 2026-07-24 14:25:19 +0800 | 恢复中 | cycle 3 failover RTO=68548ms (TPS recovered to steady band) |
| 2026-07-24 14:25:19 +0800 | 恢复中 | cycle 3: holding fault 58s more (total 300s down) before recover |
| 2026-07-24 14:26:16 +0800 | 恢复中 | cycle 3: recovering node after fault hold (deadline reached) |
| 2026-07-24 14:26:18 +0800 | 恢复中 | cycle 3 node restart duration=1796ms (recover→live) |
| 2026-07-24 14:26:34 +0800 | 恢复中 | cycle 3 per-fault RPO missing=0 absDelta=0 accounted=25193 |
| 2026-07-24 14:26:34 +0800 | 恢复后稳态 | chaos cycles complete (3 round(s)) |
| 2026-07-24 14:26:34 +0800 | 恢复后稳态 | per-fault RPO captured per cycle; skip full-run post snapshot |
| 2026-07-24 14:26:34 +0800 | 一致性验证 | consistency + RPO/RTO |
| 2026-07-24 14:26:34 +0800 | 已完成 | experiment completed |

## 10. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`steady/ha`
- UI build：`0.1.0-SNAPSHOT built 2026-07-24T01:26:55Z`
- standalone_ui：`True`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
