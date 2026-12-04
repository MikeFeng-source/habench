# 压测相关：数据库内核问题汇总

**范围：** habench 实验室矩阵（A1–A7 及补测）、dbench.cn 已归档/上线压测报告。  
**不含：** KaiwuDB 主备复制、WAL 复制、RaftLog 断电审查、Zipkin 内核路径分析等非压测对话。  
**原则：** 只记**数据库侧**问题；工具配置（JDBC URL、Token、UI OOM、并发多开实例）不记。  
**格式：** 失败问题 → 原因（可无更细根因）。  
**整理时间：** 2026-10-08（跨历史压测对话，不限单轮）。

---

## 1. 测试与版本背景

| Suite | 场景 | 与本文件相关的结论 |
|-------|------|-------------------|
| A1 / A2 | TPC-C wh10 · 1h | CRDB 高失败率已上站标注 |
| A3 | TPC-C wh50+wh100 · PG/MySQL/TiDB | 通过 |
| A4 | TPC-C wh100 · 7 库 | OB / CRDB / YB 多次数据库侧失败 |
| A5 | sysbench 64×1h · 7 库 | 通过 |
| A6 | sysbench 64×8h · 7 库 | CRDB 无 license 时实质失败 |
| A7 | TSBS 写+读 | 通过（过程失败多为工具侧，已排除） |
| HA 报告 | Sysbench Kill / q500 等 | KaiwuDB 曾校验 FAILED；CRDB 等见分库报告 |

| 产品 | 版本（实验室实测） |
|------|-------------------|
| PostgreSQL | **16.4** |
| MySQL | **8.0.41** |
| TiDB | **v8.5.0** |
| KaiwuDB | **V3.2.2_BETA1-325-ga9bf6d7a4f** |
| OceanBase | **4.5.0.0** |
| CockroachDB | **v25.4.3** |
| YugabyteDB | **2026.1.0.0**（b118） |
| TDengine | **3.3.6.13** |
| Apache IoTDB | **2.0.10** |
| InfluxDB 3 Core | **3.11.2** |

---

## 2. CockroachDB **v25.4.3**

### 2.1 无 License → 并发事务上限（长稳压测实质失败）

| 项 | 内容 |
|----|------|
| **失败问题** | A6 sysbench 64×8h 套件虽标 OK，日志大量 `No license installed. The maximum number of concurrently open transactions has been reached`；错误约 **55.6 亿 / 57.3 亿 ops（~97%）**；报告 TPS 含失败、不可作性能结论 |
| **原因** | 未安装 `enterprise.license`，免费态限制同时打开事务数 |

### 2.2 TPC-C wh10 驱动失败率极高（已上线 A2）

| 项 | 内容 |
|----|------|
| **失败问题** | 仅成功 TPS 可用，但驱动失败约 **435 万笔、失败率 82.9%**，不可与低失败库横比排名 |
| **原因** | 与无 license / 并发事务限流同类或叠加（当时集群未正确放开企业能力） |

### 2.3 A4 TPC-C wh100 装数：副本不可用

| 项 | 内容 |
|----|------|
| **失败问题** | LoadData（`loadWorkers=24`）中止：`replica unavailable` + `waiting ~61s for slow proposal ConditionalPut` |
| **原因** | 大仓并行写入时某 range 提案长时间卡住、副本无法服务（过载/滞后类，**无更深定论**） |

### 2.4 默认 Serializable 下装数冲突中止

| 项 | 内容 |
|----|------|
| **失败问题** | 装数多轮 `RETRY_ASYNC_WRITE_FAILURE` 后 statement 关闭 → LoadData abort |
| **原因** | 高并发装数下 serializable 冲突；改用 Read Committed（`habench`）后同类装数更稳 |

---

## 3. OceanBase **4.5.0.0**

### 3.1 租户内存打满 + 建索引超时（A4 wh100）

| 项 | 内容 |
|----|------|
| **失败问题** | 装数早期大量 `No memory or reach tenant memory limit`；随后 `ensureIndexes` 约 16–17min `Timeout`（`ob_query_timeout`≈1000s） |
| **原因** | 默认/实验室租户内存偏小（曾见 unit 约 **2GB**）+ `loadWorkers=24`；半残数据上大表 DDL 超时 |

### 3.2 装数事务被服务端杀掉（A4 重测）

| 项 | 内容 |
|----|------|
| **失败问题** | 库已就绪后仍 FAIL：`Transaction is killed` / `Transaction context does not exist` |
| **原因** | 租户资源或超时策略杀事务；**无更细定论** |

> A5/A6 sysbench 可跑通。缺 `test` 库属环境准备，不记。

---

## 4. YugabyteDB **2026.1.0.0**

### 4.1 A4 wh100 装数：后端连接被掐断

| 项 | 内容 |
|----|------|
| **失败问题** | LoadData 中途：`I/O error ... backend` + `由于管理员命令中断联接` → 装数中止 |
| **原因** | 后端被管理员命令/进程重启类操作断开（OOM killer、节点重启等可能）；**未钉死单一 bug** |
| **后续** | 2026-10-08 重测 **OK** |

### 4.2 压测前集群：YSQL Not Ready

| 项 | 内容 |
|----|------|
| **失败问题** | `yugabyted` Running 但 **YSQL Not Ready**，压测/preflight 连库失败或即断 |
| **原因** | YSQL 共享内存（如 `shm_open`）丢失等，PG 层未就绪 |

---

## 5. KaiwuDB **V3.2.2_BETA1-325-ga9bf6d7a4f**

### 5.1 A4 TPC-C wh100：高事务失败/重试（套件仍 OK）

| 项 | 内容 |
|----|------|
| **失败问题** | 实验跑完，但 `failed_transactions_driver`≈**26101**；大量 `TransactionRetry*` / `NEW_LEASE_PREVENTS_TXN` / `RETRY_ASYNC_WRITE_FAILURE` |
| **原因** | 高并发下 lease 刷新与事务冲突重试；吞吐需结合失败事务看 |

### 5.2 HA Kill 压测：恢复后行数校验未通过

| 项 | 内容 |
|----|------|
| **失败问题** | Sysbench 进程 Kill 后服务可恢复（RTO≈12.14min），表级行数差分未归零 → **FAILED** |
| **原因** | 故障恢复后一致性校验未通过（具体丢数机制报告未展开） |

### 5.3 长稳 SQL 压测波动不通过（Console 71）

| 项 | 内容 |
|----|------|
| **失败问题** | 约 24h DML：**波动占比 26.1%**（阈值 ≥5% 即不通过） |
| **原因** | 启动段掉零 + 后期 INSERT 振荡；后期与存储/Raft 延迟升高相关。**该次稳定性判定不通过** |

---

## 6. 本压测矩阵中未见内核级失败的库

PostgreSQL **16.4**、MySQL **8.0.41**、TiDB **v8.5.0**、TDengine **3.3.6.13**、IoTDB **2.0.10**、InfluxDB 3 **3.11.2** —— A3–A7 相关正式结果通过（或过程问题已判定为工具侧）。

---

## 7. 速查表

| 库 | 版本 | 失败问题 | 原因 |
|----|------|----------|------|
| CockroachDB | v25.4.3 | A6 长稳几乎全失败 | 无 license → 并发事务上限 |
| CockroachDB | v25.4.3 | A2 失败率 82.9% | 高失败（license/限流相关） |
| CockroachDB | v25.4.3 | A4 wh100 装数中止 | replica unavailable / raft 提案卡住 |
| CockroachDB | v25.4.3 | 装数 abort | Serializable 下异步写冲突 |
| OceanBase | 4.5.0.0 | A4 装数+建索引失败 | 租户内存打满 + query timeout |
| OceanBase | 4.5.0.0 | A4 重测装数中止 | 事务被服务端杀掉（细节未定） |
| YugabyteDB | 2026.1.0.0 | A4 装数中止 | 后端被管理员命令/进程中断 |
| YugabyteDB | 2026.1.0.0 | preflight/连库失败 | YSQL Not Ready（shm 等） |
| KaiwuDB | V3.2.2_BETA1… | A4 高失败事务 | lease/事务冲突重试 |
| KaiwuDB | V3.2.2_BETA1… | HA Kill 校验 FAILED | 恢复后行数差分未归零 |
| KaiwuDB | （71 长稳） | SQL 波动 26.1% 不通过 | 掉零 + 后期存储延迟振荡 |

---

## 8. 证据位置（75 / 本地）

| 主题 | 路径 |
|------|------|
| A4 OB 内存/超时 | `/data/fyx/habench/generated/batch/a-suite-a4-20260924-002931.log` |
| A6 CRDB 无 license | `…/reports/sysbench-cockroachdb-stress-64-8h-20260926094303/` |
| A4 CRDB / YB | `…/batch/a2-a4-a6-crdb-ob-yb-20260929-090714/` |
| A4 OB 杀事务 / YB 成功 | `…/batch/a4-ob-yb-rerun-20261008-022339/` |
| KaiwuDB A4 失败事务 | `…/reports/tpcc-kaiwudb-wh100-stress-1h-20260924041451/` |
| 矩阵总览 | 本目录 `A1-A7-SUMMARY.md`、`DB-VERSIONS-AND-CONFIG.md` |
| 站点口径 | `dbench.cn`：`docs/报告场景评估-20260929.md`、`src/data/haReports.ts` |
