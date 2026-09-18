# HABenchmark HA 实验报告：sysbench-kaiwudb-stress-32-10m

- **生成时间**：2026-07-22 10:14:17 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`demo-enrich`
- **驱动**：sysbench
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过**
- **说明**：实验完成且一致性校验通过（或未启用严格校验）。

> **看图请打开同目录 [`report.html`](report.html)**（浏览器打开）。 Cursor / VS Code 的 Markdown 预览默认禁用 `data:` 图片，外链也常不渲染。

## 1. 发压时序图

未生成时序图（无 TPS 数据或 matplotlib 不可用）。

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
| 测试类型 | stress（steady=限速 · stress=不限速） |
| Chaos / HA | 关闭 |
| Insert HA 对账 | 否 |
| 限制 TPS（governor） | 未限速 / disabled |
| 发压线程数（连接数） | 32 |
| 表数 / 表前缀 | 4 / sbtest |
| 每表初始行数 | 10000 |
| recreateSchema | 是 |
| 负载混合 | mixed OLTP |
| mix 权重 | point_select=10, simple_range=15, sum_range=5, order_range=5, distinct_range=5, index_update=15, non_index_update=15, delete=15, insert=15 |
| 阶段时长 | load=0s · warmup=60s · steady=510s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| 初始化时长（PREPARING） | 1.00 min |
| 初始化数据量 | 4 表 × 10000 行/表 ≈ **40,000** 行（schema 灌数） |
| 是否建表/灌数 | recreateSchema=true |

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
| 稳态 TPS | 150.0 |
| 业务 RTO（最差） | — |
| 节点重启耗时（最差） | — |
| 故障注入时刻 | — |
| 业务恢复时刻 | — |

### 5.2 RPO / 对账

Legacy RPO：**请求落差** = `max(0, baselineSuccess − postSuccess)`；**行差绝对值** = 快照表 `|Δ|` 之和。持续发压且 postSuccess 增大时，请求落差常为 0，不宜单独当作「数据未丢」的证明。

| 指标 | 值 |
| --- | --- |
| RPO 窗口策略 | full |
| RPO（缺失行 / 请求落差） | 0 |
| 行差绝对值 | 0 |
| 一致性校验 | — |
| Insert HA 对账 | 否 |
| Chaos | 关闭 |

### 5.3 发压侧快照

| 指标 | 值 |
| --- | --- |
| 窗口 TPS 时序 | avg=140.0 min=100.0 max=180.0 (n=10) |

## 6. Chaos

未启用 Chaos。

## 7. 实验时间线

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 1970-01-01 08:16:40 +0800 | 已创建 | x |
| 1970-01-01 08:33:20 +0800 | 准备中 | prep |
| 1970-01-02 01:13:20 +0800 | 预热 | warm |
| 1970-01-03 10:33:20 +0800 | 稳态基线 | steady |
| 1970-01-10 09:13:20 +0800 | 已完成 | done |

## 8. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
