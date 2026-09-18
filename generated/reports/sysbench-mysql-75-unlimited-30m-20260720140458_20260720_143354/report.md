# HABenchmark HA 实验报告：sysbench-mysql-75-unlimited-30m

- **生成时间**：2026-07-20 16:00:50 +0800
- **UI**：[/#/experiment](/#/experiment)
- **实验 ID**：`sysbench-mysql-75-unlimited-30m-20260720140458`
- **驱动**：—
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过**
- **说明**：实验完成且一致性校验通过（或未启用严格校验）。

> **看图请打开同目录 [`report.html`](report.html)**（浏览器打开）。 Cursor / VS Code 的 Markdown 预览默认禁用 `data:` 图片，外链也常不渲染。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

文件：[`report_tps.png`](./report_tps.png) · 竖虚线为 inject / recover。

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | MySQL/TiDB |
| 数据库版本 | — |
| 连接策略 | failover |
| JDBC URL | `jdbc:mysql://10.110.105.75:3306/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&connectTimeout=2000&socketTimeout=120000` |

## 3. 启动 / 重启命令

未在实验配置 / API `environment.chaos` 中找到 recoverCommand。
请用 `--experiment-yaml` 传入实验 YAML，或升级 UI/JAR 以发布 `environment` 字段。

## 4. 数据库节点硬件配置

未提供硬件信息。可用 `--meta` 指定，或加 `--collect-hw` 经 SSH 采集（需 YAML 中的 sshUser/sshPort/节点）。

## 5. 关键指标

### 5.1 业务 RTO vs 节点重启

- **业务 RTO**：inject → 发压端 TPS 回到稳态带（最差一轮）。当前实现**不会**在 inject 后主动 soft-reconnect，需等 sticky 连接报错（可接近 `socketTimeout`），因此可能偏大、偏抖；**RTO=0 不代表没杀过机**（无 TPS 跌落或发压已挂时会出现）。
- **节点重启耗时**：`recoverCommand` 开始 → 进程/端口存活检查通过。与业务 RTO 独立；杀过机但业务 RTO=0 时仍应看此项。

| 指标 | 值 |
| --- | --- |
| 稳态 TPS | 375.7 |
| 业务 RTO（最差） | 0 ms |
| 节点重启耗时（最差） | — |
| 故障注入时刻 | 2026-07-20 14:33:24 +0800 |
| 业务恢复时刻 | 2026-07-20 14:33:24 +0800 |
| 各轮业务 RTO (ms) | 0 |
| 注意 | 业务 RTO=0 但时间线/标记显示有故障注入：请结合节点重启耗时与 TPS 图判断，勿解读为「未发生切换」。 |

### 5.2 RPO / 对账

Legacy RPO：**请求落差** = `max(0, baselineSuccess − postSuccess)`；**行差绝对值** = 快照表 `|Δ|` 之和。持续发压且 postSuccess 增大时，请求落差常为 0，不宜单独当作「数据未丢」的证明。

| 指标 | 值 |
| --- | --- |
| RPO 窗口策略 | full |
| RPO（缺失行 / 请求落差） | 0 |
| 行差绝对值 | 0 |
| 一致性校验 | 通过 |
| Insert HA 对账 | 否 |
| Chaos | 关闭 |

### 5.3 发压侧快照

| 指标 | 值 |
| --- | --- |
| 窗口 TPS 时序 | avg=372.3 min=322.9 max=399.9 (n=171) |

## 6. Chaos

| 项 | 值 |
| --- | --- |
| 模式 | noop |
| 场景 | noop |
| 目标主机 | — |
| UID | — |
| 已销毁 | 是 |
| 命令 | `noop` |
| 注入消息 | — |
| 周期间隔 (s) | — |

## 7. 实验时间线

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-07-20 14:04:58 +0800 | 已创建 | experiment created |
| 2026-07-20 14:04:58 +0800 | 准备中 | driver.prepare() |
| 2026-07-20 14:05:16 +0800 | 预热 | starting load + governor |
| 2026-07-20 14:05:36 +0800 | 稳态基线 | baseline window |
| 2026-07-20 14:33:24 +0800 | 故障注入 | chaos inject |
| 2026-07-20 14:33:24 +0800 | 故障注入 | fault injected scenario=noop |
| 2026-07-20 14:33:24 +0800 | 业务跌落 | observing degradation |
| 2026-07-20 14:33:24 +0800 | 业务跌落 | monitoring tpm drop |
| 2026-07-20 14:33:24 +0800 | 恢复中 | awaiting recovery |
| 2026-07-20 14:33:24 +0800 | 恢复中 | noop synthetic recovery (rtoMs=0) |
| 2026-07-20 14:33:24 +0800 | 恢复中 | chaos experiment destroyed after recovery |
| 2026-07-20 14:33:24 +0800 | 恢复后稳态 | post-recovery steady window |
| 2026-07-20 14:33:54 +0800 | 一致性验证 | consistency + RPO/RTO |
| 2026-07-20 14:33:54 +0800 | 已完成 | experiment completed |

## 8. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：``

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
