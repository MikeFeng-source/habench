# habench HA 验证平台功能规格书

*开务数据库*

# **功能规格书**

habench：YAML 实验编排 · 多驱动负载 · Chaos · RTO/RPO 校验 · Jetty+React UI

---

| 属性 | 内容 |
|------|------|
| 版本 | v1.0 |
| 日期 | 2026-07-10 |
| 状态 | 已落地（与实现对齐） |
| 产品 | habench |
| 飞书文档（评审主文档） | https://zzqonnd3sc.feishu.cn/docx/UUM2d6u6KolNluxu6i3cd2SKnzh |
| 关联设计文档 | [`habench-platform-hardening-design.md`](habench-platform-hardening-design.md) · [飞书设计文档](https://zzqonnd3sc.feishu.cn/docx/NXDodXwTloVmFnxKv46cNDVkn8b) |
| 代码权威 | [`ARCHITECTURE.md`](ARCHITECTURE.md)、`control/experiment/*Config` |

---

> **结论：** 本规格定义 habench 作为通用 JDBC HA 验证平台的对外能力：YAML 实验、TPC-C/Sysbench/TSBS 驱动、Chaos 注入、RTO/RPO 校验、安全默认 UI 与分进程 ingest。设计动机与方案对比见关联设计文档；本文以可验收的功能/接口/约束为准。

---

# 1. 文档说明

## 1.1 术语与缩写解释

| 缩写、术语 | 解释 |
|------------|------|
| habench | 通用 JDBC HA / 负载验证平台（独立产品，非 BenchmarkSQL 改版） |
| Experiment YAML | 描述一次实验的配置文件（driver / phases / chaos / verify / connections） |
| LoadDriver | 负载驱动：tpcc / sysbench / tsbs |
| Accounting HA | 以「基线行数 + 已记账成功插入 ≈ 故障后行数」做一致性校验 |
| RTO | 故障注入后 TPS 恢复到阈值并稳定的时间 |
| RPO / rpo_requests | 一致性相关：行差或成功请求跌落（legacy） |
| Preflight | 实验启动前依赖与配置安全检查 |
| Ingest | 独立实验 JVM 向 UI 推送 metrics / experiment state |
| noop Chaos | 仅记录注入时刻的合成故障，用于冒烟与无破坏性联调 |

---

# 2. 规格介绍

## 2.1 摘要

### 2.1.1 对需求的简要说明

| 需求标题 | 说明 |
|----------|------|
| HA 验证平台能力固化 | 用 YAML 一键跑负载 + 故障 + RTO/RPO 校验，覆盖 TPC-C / Sysbench / TSBS |
| 默认可控 | UI 默认本机、可鉴权；禁止任意路径启实验 |
| 可观测可分进程 | CLI 实验可向 UI ingest，不强制同 JVM |
| 可回归 | 分层冒烟：单元快绿；有 Docker 时跑编排真链路 |

用户需要在单机或多节点 JDBC 目标上，可重复地验证故障注入后的恢复时间与数据一致性，并在浏览器中观察实时指标。

### 2.1.2 对解决方案的简要说明

提供 `Habench --serve` / `--experiment` 双入口；YAML 驱动 `ExperimentOrchestrator`；三驱动 + Chaos（noop/docker/chaosblade/command）+ Verify；Jetty+React UI 默认 loopback，支持 token 与 ingest。

## 2.2 面向客户群体和场景

- **客户群体：** 数据库 HA / 业务连续性验证人员、性能测试工程师、分布式数据库研发与 QA
- **场景：** 计划性/非计划性节点故障下的 RTO 测量；insert 路径数据一致性（Accounting HA）；OLTP（TPC-C/Sysbench）与时序写入（TSBS cpu-only）对比
- **角色：** 实验编排者（写 YAML）、运维（Chaos/Docker）、开发者（看 Overview 指标与报告）

## 2.3 需要满足的标准或规范

- RTO/RPO 概念对齐业界灾备能力讨论（如 GB/T 20988 中的恢复目标语义）；**本工具测量的是负载侧观测值**，不替代数据库产品自身的灾备等级宣称
- TPC-C 负载语义参考 TPC-C 规范；修改 think/keying 倍数会偏离官方合规结果（见 [`PROPERTIES.md`](PROPERTIES.md)）
- 对外许可证：Apache 2.0 声明 + TPC-C 驱动 GPLv2 渊源（见 [`LICENSING.md`](LICENSING.md)）

## 2.4 详细的问题声明和解决方案大纲

| 问题 | 影响 | 规格解决 |
|------|------|----------|
| UI 裸奔 / 任意 YAML 路径 | 局域网可启实验、可读敏感文件 | 默认 bind 127.0.0.1；非 loopback 强制 token；start-yaml 沙箱 |
| 指标绑死同 JVM | 无 UI 时看不到实时图 | CLI → UI ingest（metrics + experiment state） |
| 驱动 HA 不对等 | 仅 Sysbench 可严格行账 | TPC-C `TpccAccounting`；TSBS 写窗口记账；统一 verify |
| 驱动崩溃假成功 | 报告误导 | `DriverStatus.FAILED` → 实验 FAILED |
| 缺真链路回归 | 编排回归靠手工 | L0 单元 + L1 Failsafe 冒烟 + L2 Docker Chaos |

---

# 3. 功能规格详述以及对现有产品的影响

## 3.1 运行模式与入口

| 模式 | 入口 | 行为规格 |
|------|------|----------|
| UI | `Habench --serve` / `runUIServer.sh` | 默认 `127.0.0.1:8080`；可 `--bind`/`--port`/`--token`/`--metrics-store` |
| CLI 实验 | `Habench --experiment <yaml>` / `runExperiment.sh` | 独立 JVM 跑编排；若设 `HABENCH_UI_URL` 则 ingest |
| 可选同进程 | `HABENCH_EXPERIMENT_IN_UI=1` | 将实验提交到 UI 进程（兼容旧路径） |

```bash
HABENCH_BIND=127.0.0.1          # 默认
HABENCH_UI_TOKEN=...            # 非 loopback 必填
HABENCH_EXPERIMENT_ROOT=...     # YAML 沙箱根（可选）
HABENCH_UI_URL=http://127.0.0.1:8080
```

> **约束：** 非 loopback bind 且无 token → 启动失败（IllegalArgumentException）。

## 3.2 实验 YAML 规格

顶层映射 `ExperimentConfig`。关键字段：

| 字段 | 类型/默认 | 说明 |
|------|-----------|------|
| `name` | string / unnamed | 实验名 |
| `driver.type` | tpcc\|sysbench\|tsbs | 负载类型 |
| `driver.propertiesFile` | string | TPC-C JDBC properties |
| `driver.prepareSchema` | bool / false | TPC-C：缺表时建库加载 |
| `driver.sysbench.*` | tables/tableSize/threads/mix… | Sysbench 规模与混合 |
| `driver.tsbs.*` | target/useCase/scale/runQueries… | TSBS；useCase 本期仅 cpu-only |
| `governor.*` | enabled/targetTps/nopm… | 速率/NOPM 治理 |
| `phases.*` | warmingUpSec/steadySec/… | 相位时长与 RTO 阈值 |
| `phases.loadDurationSec` | int / 0 | >0 则定时负载，跳过故障路径 |
| `chaos.*` | mode/scenario/docker… | 见 §3.4 |
| `snapshot.tables` | list | 行数快照表；Accounting 须安全表 |
| `verify.*` | enabled/maxRowDelta/accountingHa… | 见 §3.5 |
| `connections` | list | JDBC 端点列表 |
| `connectionStrategy` | failover\|round-robin\|random | 默认 failover |

**phases RTO 相关默认：** `degradeTpmRatio=0.5`，`recoveryTpmRatio=0.95`，`recoveryStableSec=30`，`recoveryTimeoutSec=600`，`quiesceBeforeFault=false`（故障中不断流；`true` 则 inject 前排空并发压全员重连），`quiesceDrainSec=10`。

## 3.3 负载驱动规格

| type | 能力 | 规格要点 |
|------|------|----------|
| tpcc | 经典 TPC-C + 可选 prepareSchema | Accounting：history/oorder/order_line；Generic 与 Oracle/PG stored-proc 均挂钩记账 |
| sysbench | OLTP mix / insert-only | insert-only 自动 Accounting HA；表前缀默认 sbtest |
| tsbs | 进程内 generate/load + 可选 query | target：kaiwudb2.0 / postgresql / tdengine 等；useCase=cpu-only；TDengine query 为降级 SQL |

驱动线程异常退出必须置 `FAILED`，编排不得以 COMPLETED 结束。

## 3.4 Chaos 规格

| chaos.mode | 行为 |
|------------|------|
| noop | 仅记录 inject 时间戳（合成恢复） |
| command | 执行配置的 shell 命令 |
| docker | stop/kill/recover 容器；可选 autoStart 样例 compose；默认 init 二进制 `./db` |
| chaosblade | local 或 remote SSH；场景见 catalog |

**ChaosBlade 场景 ID（可逆性）：** kill-db-process（否）、kill-process-by-pid（否）、kill-process-by-cmd（否）、process-stop（是）、network-delay/loss/drop/occupy（是）、cpu-fullload（是）。

**循环注入：** `cycleIntervalSec>0` 时按间隔 inject/recover；不可逆故障需 `recoverCommand`。

## 3.5 RTO / RPO 与 Verify 规格

| 模式 | 触发条件 | 通过条件 |
|------|----------|----------|
| Accounting HA | `verify.accountingHa=true`，或 Sysbench insert-only / TSBS write 自动 | 各 `snapshot.tables`：`post ≈ baseline + accounted`（容差 maxRowDelta） |
| Legacy delta | 未启用 accounting | 快照行差 ≤ maxRowDelta |
| rpo_requests | 始终可报告 | 仅当 `maxRpoRequests≥0` 且跌落超阈值时失败（默认 -1 不强制） |

**Preflight：** Accounting HA 下拒绝不安全 TPC-C 表（如 warehouse/stock 等非单调插入表）；UI 默认安全表为 history / oorder / order_line。

**RTO：** 每轮故障单独测量：`inject →` 滑动窗口 TPS 跌破 degrade → 回升并稳定 `recoveryStableSec` → `rto_ms`。`degradeDetectTimeoutSec` 内未跌破则 `rto_ms=0`。循环故障取各轮 **worst**（`report.cycle_rto_ms` 保留样本），禁止用首轮 inject 到末轮 recover 的墙钟跨度。超时 → 失败路径。

## 3.6 UI / HTTP API 规格

| 方法 | 路径 | 鉴权 | 说明 |
|------|------|------|------|
| GET | `/api/status/snapshot` | 读 | 状态快照 |
| GET | `/api/ts/query` | 读 | 驱动时序 |
| GET | `/api/cluster/ts/query` | 读 | 可选集群代理 |
| GET | `/api/experiments/current\|status` | 读 | 当前实验；ingest 过期时非终态可改写为 `INTERRUPTED` |
| POST | `/api/experiments/start` | **写** | JSON 启实验 |
| POST | `/api/experiments/start-yaml` | **写** | 沙箱内 YAML；禁 `..` 与越界绝对路径 |
| POST | `/api/metrics/ingest` | **写** | CLI 推送时序 |
| POST | `/api/experiments/ingest` | **写** | CLI 推送实验状态 |
| GET | `/api/chaos/scenarios` | 读 | 场景目录 |

**UI 路由：** `#/monitor`（发压监控，含时间范围）、`#/experiment`（HA 时间线/RTO·RPO，窗口跟 timeline）、`#/experiment/config`、`#/statements`。

配置了 token 时，写接口需 `Authorization: Bearer <token>` 或 `X-Habench-Token`。静态 UI 资源可放行。

## 3.7 对现有产品的影响

- **行为变更：** UI 默认不再监听 0.0.0.0；开放绑定必须 token
- **行为变更：** start-yaml 不再接受任意绝对路径
- **行为变更：** 驱动崩溃导致实验 FAILED（原先可能误 COMPLETED）
- **行为变更：** CLI ingest 中断后，`/api/experiments/current` 可将粘滞非终态改写为 `INTERRUPTED`
- **行为变更：** HA 实验页不再提供时间范围控件（曲线窗口固定为实验 timeline）
- **兼容：** 旧 YAML 仍可跑；需 Accounting 时显式设表与 accountingHa
- **样例：** 去品牌化 rename（cluster-local / sample-3node）；旧 kwbase 文件名移除
- **许可文档：** 新增 LICENSING 口径，不改变运行时行为

---

# 4. 功能局限以及其他注意事项

- TSBS：本期仅 cpu-only；非完整 Go tsbs 套件；TDengine 查询为简化 SQL
- ChaosBlade：不强制进入默认 PR CI；依赖本机/远程 blade 与 SSH
- Docker 样例集群：镜像由 `SAMPLE_DB_IMAGE` 等覆盖，非绑定单一厂商
- TPC-C 官方合规：调整 think/keying 后结果不可宣称官方 TPC-C
- Accounting 表选错会被 preflight 拒绝，需使用单调插入表
- UI snapshot.tables：默认值正确，表单未必支持任意列表编辑

---

# 5. 场景演示

1. **本机安全 UI + Sysbench noop：** 起 UI → 沙箱内 start-yaml → Overview 见指标 → COMPLETED
2. **CLI ingest：** 先 UI，再 `HABENCH_UI_URL` 跑 CLI 实验，浏览器实时更新
3. **Accounting HA：** Sysbench insert-only 或 TPC-C accountingHa + 安全表 → verify 通过
4. **Docker Chaos：** mode=docker，注入 stop 后恢复，实验不因配置错误失败（L2 IT）
5. **负例：** `file=../../etc/passwd` → 400；非 loopback 无 token → UI 拒启

```bash
mvn -Dskip.ui=true test
mvn -Dskip.ui=true -Psmoke verify
./scripts/smoke-experiment.sh
```

---

# 6. 非功能变化事项

| 维度 | 规格 |
|------|------|
| 性能 | 默认 `mvn test` 不启容器、不显著变慢；L1 冒烟目标约 1–2 分钟级（有 Docker） |
| 安全 | 默认本机；写 API 可鉴权；YAML 沙箱 |
| 可靠性 | 驱动 FAILED 可见；preflight 失败不启负载 |
| 可维护性 | Conventional Commits（可选 hook）；ARCHITECTURE 为模块权威 |
| 兼容性 | JDK 11+；不保证与上游 Flask UI 共存 |

---

# 7. 产品文档影响

| 文档 | 影响 |
|------|------|
| ARCHITECTURE.md | 生命周期、API、Accounting、ingest 权威说明 |
| LICENSING.md / NOTICE / LICENSE | 对外许可口径 |
| BUILDING / CONTRIBUTING | 测试分层、commit 规范 |
| PROPERTIES.md / TPCC.md | TPC-C properties 仍适用 |
| 上游 Flask 教程 | 归档至 docs/archive，不再作为主路径 |
| 样例 profiles | 中性命名；旧 kwbase 文件名删除 |

---

# 8. 设计变更请求（DCR）

本规格对应设计文档中的已落地 DCR（加固里程碑），不另开未实现变更单。

| DCR 主题 | 状态 |
|----------|------|
| UI bind/token + YAML 沙箱 + ingest | 已落地 |
| 三驱动 Accounting HA 对等 | 已落地 |
| 编排 FAILED / schema bootstrap / preflight | 已落地 |
| L0/L1/L2 冒烟与去品牌化 | 已落地 |
| ChaosBlade 自动 IT / 完整 TSBS 套件 | 未纳入本期 |

设计细节与方案对比见 [`habench-platform-hardening-design.md`](habench-platform-hardening-design.md)。
