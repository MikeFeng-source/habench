# habench Bench 工具缺陷分析与改进计划

基于 A3–A6 实验室实测（75/76/77）与当前代码路径归纳。目标：减少「假成功 / 静默残缺 / 长跑不可恢复」。

---

## 1. 缺陷全景（按严重度）

### P0 — 会直接导致正式结果不可用

| ID | 缺陷 | 现象（实测） | 根因 |
|----|------|--------------|------|
| D1 | **Prepare/DDL 与 OLTP 共用短 `socketTimeout`** | TiDB/MySQL wh50/100：装数成功后 `indexCreates` 读超时；实验 FAILED | props `conn` 30–120s 面向 OLTP；大表加 PK 需数分钟 |
| D2 | **厂商服务端查询超时未纳入 DDL 路径** | OceanBase：`ensureIndexes` 约 16.5min 后 `SQLException: Timeout` | JDBC `socketTimeout=0` 不够；OB `ob_query_timeout`（约 1000s）仍杀 DDL |
| D3 | **装数 Worker 失败不 fail-fast** | OB：12× `No memory or reach tenant memory limit`，仍继续到 Orders done；残留 ~87 WH | `LoadDataWorker` 打 ERROR 后不完全中止整次 prepare |
| D4 | **自动报告依赖 JVM 拉起外部进程，易静默失败** | TiDB wh50 COMPLETED 但无 `report.md`（`Failed to exec spawn helper` / 无法 exec `python3`） | Java 25 + ProcessBuilder 拉 `/bin/sh`/`python3` 失败；runner 记 `OK_NO_REPORT` |
| D5 | **套件续跑语义不稳定** | A4：OB FAIL 后 **CRDB/YB 未跑**，却进入 A5 | `CONTINUE_ON_ERROR=1` 预期续跑；实测未覆盖剩余库（需复现：env/tee/`return fails`） |

### P1 — 高成本返工 / 矩阵缺口

| ID | 缺陷 | 现象 | 根因 |
|----|------|------|------|
| D6 | **方言 SQL 不统一（drop index）** | OB：`drop index bmsql_customer_idx1` 语法错误 | `sql.common/indexDrops.sql` 按 PG/通用写；MySQL/OB 需 `DROP INDEX … ON table` |
| D7 | **配置双轨：YAML connections vs props.conn** | YAML `socketTimeout=120s`，prepare 仍用 props 30–120s | `prepareSchema` / LoadData 只读 props；易误判「已加大超时」 |
| D8 | **健康检查过粗** | 可「仓数够 + orders 够」但 **缺 PK**；或仓数不足仍进压测 | `inspectLoad` 不校验索引/主键；OOM 后残缺数据可被部分路径放过 |
| D9 | **无官方「跳过已 OK / 从失败库续跑」** | A3/A4 多次手写 resume.sh | `run-a-suite` 每轮新 batch，不读历史 results；补跑成本高 |
| D10 | **厂商资源前置检查缺失** | OB unit 仅 2GB 内存仍开 `loadWorkers=24` | 无 tenant/memory/disk 预检；与 cgroup tip 未强制绑定 |

### P2 — 体验与可观测

| ID | 缺陷 | 说明 |
|----|------|------|
| D11 | 长跑指标体积 / 采样 | 8h 仍用 10s host 采样会膨胀；A6 已改为 30s，其它长跑档未统一 |
| D12 | 失败实验默认不产报告 | `report.onFailed=false` → 排障缺 evidence；需手工 `--from-json` |
| D13 | Java 版本漂移 | 75 上出现 Java 25 跑实验；与文档/打包假设（17）不一致，放大 spawn 问题 |
| D14 | 矩阵文档与实现滞后 | A4 曾写 3 库、A6 新建；README/计划易与脚本脱节 |

### 已缓解（本轮已改，需回归锁死）

- Hikari `maximumPoolSize` vs `loadWorkers`
- `JdbcSocketTimeouts.forDdl` + `ensureIndexes` + MySQL `Multiple primary key` 幂等跳过
- A6 YAML + `run-a6-after-a5` 衔接

---

## 2. 架构层面问题（不只是 bug）

```text
┌─────────────┐     props.conn (短超时)      ┌──────────────┐
│ Experiment  │ ───────────────────────────► │ LoadData /   │
│ YAML        │     connections[] (另一套)    │ Schema DDL   │
└─────────────┘                              └──────────────┘
       │                                            │
       │ 完成后 ProcessBuilder python3               │ 失败仅 log
       ▼                                            ▼
┌─────────────┐                              残缺 schema + FAILED
│ report.md   │◄── 常失败（D4）
└─────────────┘
       │
┌─────────────┐
│ run-a-suite │ 无 resume / 弱 continue（D5/D9）
└─────────────┘
```

核心矛盾：**「压测连接参数」与「装数/DDL 参数」未分层**；**「批调度」与「单次实验」错误语义未对齐**（实验 FAILED vs 套件是否继续 vs 报告是否必出）。

---

## 3. 改进计划

### Phase 0 — 热修（1–3 天，挡住正式误用）

| 项 | 动作 | 验收 |
|----|------|------|
| H1 | DDL 会话设置厂商超时：MySQL/TiDB/`SET SESSION`；OB `ob_query_timeout`/`ob_trx_timeout` 提到 ≥3600s | OB wh100 `ensureIndexes` 可跑完 |
| H2 | LoadData：任一 worker 致命错误（OOM/tenant memory）→ **中止 prepare 并 FAILED**，禁止半成品进 STEADY | 单测 + OB 复现装数失败即停 |
| H3 | 报告：`COMPLETED` 后若无 `report.md`，runner **自动** `python3 … --from-json` 离线补报；失败则 job 记 `FAIL_REPORT` 而非 OK_NO_REPORT | A3 类场景不再丢报告 |
| H4 | 固定实验 JVM：`runExperiment.sh` 优先 Java 17（`check-java.sh`），拒绝静默落到 25 | 日志打印实际 JAVA_HOME |
| H5 | A4 补跑脚本：OB（调内存/超时后）+ CRDB + YB；`--resume-from` 标签 | A4 7/7 或明确跳过原因 |

### Phase 1 — 配置与方言（1–2 周）

| 项 | 动作 |
|----|------|
| C1 | **连接配置分层**：`prepare.jdbc` / `load.jdbc` / `run.jdbc`（或自动对 props.conn 在 prepare 期 rewrite） |
| C2 | `sql.common` 按 dialect 拆：`indexDrops.mysql.sql` / `indexDrops.postgres.sql`；OB 走 mysql |
| C3 | `inspectLoad` 增加 **主键/必要索引检查**；缺则 `ensureIndexes` 或强制 reload |
| C4 | 生成器/`habench-generate-config`：大仓 TPC-C 默认 props `socketTimeout` 与 DDL 策略写进模板 |
| C5 | 预检插件：OB unit memory、磁盘余量、线程建议上限写入 preflight |

### Phase 2 — 批调度与矩阵（2–3 周）

| 项 | 动作 |
|----|------|
| S1 | `run-a-suite --resume <batch_dir>`：跳过 results.tsv 中 OK，重跑 FAIL/未跑 |
| S2 | 澄清并测试 `CONTINUE_ON_ERROR`：单测脚本模拟 job fail，断言后续 job 必跑；修 tee/`set -e` 陷阱 |
| S3 | 统一 `run-a4-a5-a6-serial`；矩阵状态机：`pending/running/ok/fail` + 简单 status JSON |
| S4 | `report.onFailed=true` 作为正式矩阵默认（或 FAILED 也 dump current.json + 尝试短报告） |
| S5 | A6 稳定性验收自动化：STEADY 零吞吐窗口、错误率、末段跌幅写入 SUMMARY |

### Phase 3 — 工程化（持续）

| 项 | 动作 |
|----|------|
| E1 | IT：TPC-C prepare 在 Testcontainers MySQL 上「短超时 + 大 DDL」回归 JdbcSocketTimeouts |
| E2 | 实验室 Java/Python/路径：`lab-bootstrap` 一次校验 |
| E3 | 文档：A1–A6 单一真相来源（从 `run-a-suite.sh` 生成矩阵表，避免 README 漂移） |
| E4 | 后续矩阵 A7–A9：见 [`A7-A9-PLAN.md`](A7-A9-PLAN.md)（时序 4 库场景 → 分布式 HA 对账 1h → 全库 8h 稳+HA） |
| E4 | 可选：报告改为 JVM 内渲染 Markdown（减少 ProcessBuilder 依赖） |

---

## 4. 优先级路线图（建议）

```text
本周     H1–H5（OB/报告/Java/A4 补洞）
双周内   C1–C3 + S1–S2（分层超时、resume、continue 加固）
月内     C4–C5 + S3–S5 + A6 稳定性判据
季度     E1–E4（IT、内嵌报告、文档生成）
```

---

## 5. 成功度量

| 指标 | 现状（粗） | 目标 |
|------|------------|------|
| 大仓 TPC-C prepare 因超时失败率 | 高（TiDB/MySQL/OB 均中过） | &lt;5%（同等规模） |
| COMPLETED 但无 report.md | 出现过 | 0（正式矩阵） |
| 套件 fail 后剩余库未跑 | A4 出现 | 0（CONTINUE_ON_ERROR=1） |
| 从失败库续跑人工步骤 | 高（手写 resume） | ` --resume` 一条命令 |
| A4 七库可发布 compare | 否 | 是 |

---

## 6. 不在范围（避免摊大饼）

- 重做全部 UI
- 替换 sysbench/TPC-C 实现
- 一次支持全部云厂商托管版

先做 **prepare/报告/调度** 三件套，收益最大。
