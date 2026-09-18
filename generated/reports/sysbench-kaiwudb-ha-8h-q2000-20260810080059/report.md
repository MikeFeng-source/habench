# HABenchmark 稳态/HA 实验报告：sysbench-kaiwudb-ha-8h-q2000

- **生成时间**：2026-08-10 16:54:23 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-kaiwudb-ha-8h-q2000-20260810080059`
- **驱动**：sysbench
- **报告模板**：稳态测试+高可用（steady/HA）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过（平均 TPS 1937.1，业务 RTO 4.47 min）**
- **说明**：稳态限速发压 + 节点故障注入；结论须写明 TPS 与业务 RTO。 一致性校验通过。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | KaiwuDB |
| 数据库版本 | — |
| 连接策略 | multi-host |
| JDBC URL | `jdbc:postgresql://10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269/defaultdb?sslmode=disable&loadBalanceHosts=true&targetServerType=any&connectTimeout=10&loginTimeout=10&socketTimeout=120` |

### 2.1 测试连接

| 项 | 值 |
| --- | --- |
| JDBC 节点数 | 3 |
| 连接地址（主机:端口） | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 |
| 发压并发 | sysbench threads=64 |
| 连接分配说明 | multi-host 负载均衡；发压并发合计 64，下表按节点均分（≈）。 |

| # | 名称 | 用户 | 主机:端口 | 连接数 |
| --- | --- | --- | --- | --- |
| 1 | cluster-n1 | root | 10.110.105.75:26267 | ≈22 |
| 2 | cluster-n2 | root | 10.110.105.76:26268 | ≈21 |
| 3 | cluster-n3 | root | 10.110.105.77:26269 | ≈21 |

### 2.2 测试场景与发压配置

| 项 | 值 |
| --- | --- |
| 驱动 / 场景 | sysbench |
| 测试类型 | 稳态测试（限速）· steady |
| Chaos / HA | 启用 |
| Insert HA 对账 | 否 |
| 限制 TPS（governor） | 2000 |
| 发压线程数（连接数） | 64 |
| 表数 / 表前缀 | 4 / sbtest |
| 每表初始行数 | 100000 |
| recreateSchema | 是 |
| 负载混合 | mixed OLTP |
| mix 权重 | point_select=30, index_update=10, delete=10, insert=50 |
| 阶段时长 | load=28800s · warmup=120s · run=0s |

### 2.3 初始化

| 项 | 值 |
| --- | --- |
| PREPARING 阶段耗时 | 8.54 min（含建表/灌数） |
| 初始化数据量 | 4 表 × 100000 行/表 ≈ **400,000** 行（schema 灌数） |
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

未采集节点硬件信息。

## 5. 主机资源使用（压测过程）

无主机资源时序（未开启 `collectHostMetrics` 或取回失败）。

## 6. 数据目录占用

无目录占用数据（未开启 `collectHostMetrics` 或取回失败）。

## 7. 关键指标

### 7.1 业务 RTO vs 节点重启

- **业务 RTO**：inject → 发压端 TPS 回到稳态带（最差一轮）。当前实现**不会**在 inject 后主动 soft-reconnect，需等 sticky 连接报错（可接近 `socketTimeout`），因此可能偏大、偏抖；**RTO=0 不代表没杀过机**（无 TPS 跌落或发压已挂时会出现）。
- **节点重启耗时**：`recoverCommand` 开始 → 进程/端口存活检查通过。与业务 RTO 独立；杀过机但业务 RTO=0 时仍应看此项。

| 指标 | 值 |
| --- | --- |
| 稳态 TPS（RTO 基线） | 1974.7 |
| 业务 RTO（最差） | 4.47 min |
| 节点重启耗时（最差） | 2.5 s |
| 故障注入时刻 | 2026-08-10 10:16:52 +0800 |
| 业务恢复时刻 | 2026-08-10 10:21:21 +0800 |
| 各轮业务 RTO (ms) | 75231, 268317, 77690, 74278, 73275, 70350, 87883 |
| 各轮节点重启 (ms) | 2488, 2349, 2231, 2271, 2292, 2317, 2226 |

### 7.2 RPO / 对账

Legacy RPO：**请求落差** = `max(0, baselineSuccess − postSuccess)`；**行差绝对值** = 快照表 `|Δ|` 之和。持续发压且 postSuccess 增大时，请求落差常为 0，不宜单独当作「数据未丢」的证明。

| 指标 | 值 |
| --- | --- |
| RPO 窗口策略 | full |
| RPO（缺失行 / 请求落差） | 0 |
| 行差绝对值 | 0 |
| 一致性校验 | 通过 |
| Insert HA 对账 | 否 |
| Chaos | 启用 |

### 7.3 发压侧快照

| 指标 | 值 |
| --- | --- |
| 窗口 TPS 时序 | avg=1937.1 min=8.3 max=2263.2 (n=3093) |

## 8. 发压端 SQL 指标

来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；与库内 Console 监控互补，不替代服务端指标。

> **无发压端 SQL 时序**：依赖 Console `/api/ts/query`（`driver.sql.*`）或同目录 `driver_sql.json` sidecar。常见原因：① 实验时未启动 UI（`runUIServer.sh`）；② `HABENCHMARK_UI_INGEST=0` 关闭了推送；③ 离线 `--from-json` 重生成且无 sidecar。TPS 可从 `benchmark.log` 回填，但 SQL ops / 流量 / 延迟没有日志回退源。

### 8.1 SQL ops / s

JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；mixed OLTP 时常大于 TPS（一事务多语句）。

（见上方说明）

### 8.2 SQL Byte Traffic

客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位按峰值自动换算。

（见上方说明）

### 8.3 客户端延迟：SQL Max

采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。

（见上方说明）

### 8.4 语句统计（Top by 平均延迟）

无语句快照。可能原因：实验结束时 `/api/driver/statements` 为空，或未写出同目录 `statements.json`。请确认 Console JAR 已包含完成后保留 ingest 语句行的修复，并在结束后立即生成报告。

## 9. Chaos

| 项 | 值 |
| --- | --- |
| 模式 | chaosblade |
| 场景 | kill-db-process |
| 目标主机 | — |
| UID | ssh-inject-19fea9f2577 |
| 已销毁 | 是 |
| 命令 | `[root@10.110.105.77] ssh-inject: bash /data/fyx/habenchmark/kaiwudb-inject.sh` |
| 注入消息 | chaosblade uid=ssh-inject-19fea9f2577 |
| 周期间隔 (s) | 3600 |

## 10. 实验时间线

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-08-10 08:00:59 +0800 | 已创建 | experiment created |
| 2026-08-10 08:00:59 +0800 | 准备中 | driver.prepare() |
| 2026-08-10 08:09:32 +0800 | 预热 | starting load + governor |
| 2026-08-10 08:11:32 +0800 | 稳态基线 | timed load steady window |
| 2026-08-10 08:11:50 +0800 | 稳态基线 | steady TPS baseline=1974.7 |
| 2026-08-10 09:11:50 +0800 | 故障注入 | cycle 1: wait 3600s, injecting |
| 2026-08-10 09:11:53 +0800 | 故障注入 | cycle 1 fault injected scenario=kill-db-process chaosblade uid=ssh-inject-19fe939e5f9 uid=ssh-inject-19fe939e5f9 host=root@10.110.105.75 |
| 2026-08-10 09:11:53 +0800 | 恢复中 | cycle 1: measuring failover RTO (TPS recovery) |
| 2026-08-10 09:13:05 +0800 | 恢复中 | cycle 1 failover RTO=75231ms (TPS recovered to steady band) |
| 2026-08-10 09:13:05 +0800 | 恢复中 | cycle 1: holding fault 225s more (total 300s down) before recover |
| 2026-08-10 09:16:50 +0800 | 恢复中 | cycle 1: recovering node after fault hold |
| 2026-08-10 09:16:52 +0800 | 恢复中 | cycle 1 node restart duration=2488ms (recover→live) |
| 2026-08-10 10:16:52 +0800 | 故障注入 | cycle 2: wait 3600s, injecting |
| 2026-08-10 10:16:55 +0800 | 故障注入 | cycle 2 fault injected scenario=kill-db-process chaosblade uid=ssh-inject-19fe9756e6e uid=ssh-inject-19fe9756e6e host=root@10.110.105.76 |
| 2026-08-10 10:16:55 +0800 | 恢复中 | cycle 2: measuring failover RTO (TPS recovery) |
| 2026-08-10 10:21:21 +0800 | 恢复中 | cycle 2 failover RTO=268317ms (TPS recovered to steady band) |
| 2026-08-10 10:21:21 +0800 | 恢复中 | cycle 2: holding fault 32s more (total 300s down) before recover |
| 2026-08-10 10:21:52 +0800 | 恢复中 | cycle 2: recovering node after fault hold |
| 2026-08-10 10:21:55 +0800 | 恢复中 | cycle 2 node restart duration=2349ms (recover→live) |
| 2026-08-10 11:21:55 +0800 | 故障注入 | cycle 3: wait 3600s, injecting |
| 2026-08-10 11:21:56 +0800 | 故障注入 | cycle 3 fault injected scenario=kill-db-process chaosblade uid=ssh-inject-19fe9b0f79f uid=ssh-inject-19fe9b0f79f host=root@10.110.105.77 |
| 2026-08-10 11:21:56 +0800 | 恢复中 | cycle 3: measuring failover RTO (TPS recovery) |
| 2026-08-10 11:23:12 +0800 | 恢复中 | cycle 3 failover RTO=77690ms (TPS recovered to steady band) |
| 2026-08-10 11:23:12 +0800 | 恢复中 | cycle 3: holding fault 223s more (total 300s down) before recover |
| 2026-08-10 11:26:55 +0800 | 恢复中 | cycle 3: recovering node after fault hold |
| 2026-08-10 11:26:57 +0800 | 恢复中 | cycle 3 node restart duration=2231ms (recover→live) |
| 2026-08-10 12:26:57 +0800 | 故障注入 | cycle 4: wait 3600s, injecting |
| 2026-08-10 12:26:59 +0800 | 故障注入 | cycle 4 fault injected scenario=kill-db-process chaosblade uid=ssh-inject-19fe9ec8505 uid=ssh-inject-19fe9ec8505 host=root@10.110.105.76 |
| 2026-08-10 12:26:59 +0800 | 恢复中 | cycle 4: measuring failover RTO (TPS recovery) |
| 2026-08-10 12:28:11 +0800 | 恢复中 | cycle 4 failover RTO=74278ms (TPS recovered to steady band) |
| 2026-08-10 12:28:11 +0800 | 恢复中 | cycle 4: holding fault 226s more (total 300s down) before recover |
| 2026-08-10 12:31:57 +0800 | 恢复中 | cycle 4: recovering node after fault hold |
| 2026-08-10 12:31:59 +0800 | 恢复中 | cycle 4 node restart duration=2271ms (recover→live) |
| 2026-08-10 13:31:59 +0800 | 故障注入 | cycle 5: wait 3600s, injecting |
| 2026-08-10 13:32:02 +0800 | 故障注入 | cycle 5 fault injected scenario=kill-db-process chaosblade uid=ssh-inject-19fea281429 uid=ssh-inject-19fea281429 host=root@10.110.105.75 |
| 2026-08-10 13:32:02 +0800 | 恢复中 | cycle 5: measuring failover RTO (TPS recovery) |
| 2026-08-10 13:33:12 +0800 | 恢复中 | cycle 5 failover RTO=73275ms (TPS recovered to steady band) |
| 2026-08-10 13:33:12 +0800 | 恢复中 | cycle 5: holding fault 227s more (total 300s down) before recover |
| 2026-08-10 13:36:59 +0800 | 恢复中 | cycle 5: recovering node after fault hold |
| 2026-08-10 13:37:02 +0800 | 恢复中 | cycle 5 node restart duration=2292ms (recover→live) |
| 2026-08-10 14:37:02 +0800 | 故障注入 | cycle 6: wait 3600s, injecting |
| 2026-08-10 14:37:04 +0800 | 故障注入 | cycle 6 fault injected scenario=kill-db-process chaosblade uid=ssh-inject-19fea639be2 uid=ssh-inject-19fea639be2 host=root@10.110.105.76 |
| 2026-08-10 14:37:04 +0800 | 恢复中 | cycle 6: measuring failover RTO (TPS recovery) |
| 2026-08-10 14:38:12 +0800 | 恢复中 | cycle 6 failover RTO=70350ms (TPS recovered to steady band) |
| 2026-08-10 14:38:12 +0800 | 恢复中 | cycle 6: holding fault 230s more (total 300s down) before recover |
| 2026-08-10 14:42:02 +0800 | 恢复中 | cycle 6: recovering node after fault hold |
| 2026-08-10 14:42:04 +0800 | 恢复中 | cycle 6 node restart duration=2317ms (recover→live) |
| 2026-08-10 15:42:04 +0800 | 故障注入 | cycle 7: wait 3600s, injecting |
| 2026-08-10 15:42:06 +0800 | 故障注入 | cycle 7 fault injected scenario=kill-db-process chaosblade uid=ssh-inject-19fea9f2577 uid=ssh-inject-19fea9f2577 host=root@10.110.105.77 |
| 2026-08-10 15:42:06 +0800 | 恢复中 | cycle 7: measuring failover RTO (TPS recovery) |
| 2026-08-10 15:43:32 +0800 | 恢复中 | cycle 7 failover RTO=87883ms (TPS recovered to steady band) |
| 2026-08-10 15:43:32 +0800 | 恢复中 | cycle 7: holding fault 213s more (total 300s down) before recover |
| 2026-08-10 15:47:04 +0800 | 恢复中 | cycle 7: recovering node after fault hold |
| 2026-08-10 15:47:06 +0800 | 恢复中 | cycle 7 node restart duration=2226ms (recover→live) |
| 2026-08-10 16:47:06 +0800 | 恢复后稳态 | chaos cycles complete (7 round(s)) |
| 2026-08-10 16:47:06 +0800 | 一致性验证（RPO 会计） | consistency + RPO/RTO |
| 2026-08-10 16:47:06 +0800 | 已完成 | experiment completed |

## 11. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- 报告模板：`steady/ha`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
