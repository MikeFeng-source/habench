# habench 平台加固与多驱动 HA 验证设计文档

*开务数据库*

# **设计文档**

habench：平台加固、多驱动 HA 对等、冒烟分层与产品去品牌化

---

| 属性 | 内容 |
|------|------|
| 版本 | v1.0 |
| 日期 | 2026-07-10 |
| 状态 | 已落地（设计回顾 + 实现对齐） |
| 范围 | habench 产品正确性、安全默认、多驱动 HA 对等、测试分层、UI/文档清理 |
| 代码分支 | `harden/ha-platform-correctness-smoke` |
| 飞书文档（评审主文档） | https://zzqonnd3sc.feishu.cn/docx/NXDodXwTloVmFnxKv46cNDVkn8b |
| 本地镜像 | 本文 + [`ARCHITECTURE.md`](ARCHITECTURE.md) |
| 关联规格书 | [`habench-platform-spec.md`](habench-platform-spec.md) |

---

> **结论：** 将 habench 从「实验室可用」收成「默认可控、多驱动 HA 对等、可分层冒烟」的 HA 验证平台。已落地：UI 安全默认与 ingest 解耦、TPC-C/Sysbench/TSBS HA 对等、编排失败可见、Docker Chaos L2、Failsafe 冒烟、去品牌化样例与文档/许可口径。

---

# 文档说明

## 术语与缩写解释

| 名词 | 解释 |
|------|------|
| habench | 独立的 JDBC HA / 多场景负载验证平台（TPC-C / Sysbench / TSBS + Chaos + Verify + UI）；非 BenchmarkSQL 改版 |
| ExperimentOrchestrator | YAML 实验生命周期编排器（PREPARING → … → VERIFYING → COMPLETED/FAILED） |
| LoadDriver | 负载驱动 SPI：Tpcc / Sysbench / Tsbs |
| Accounting HA | 以「基线行数 + 已记账成功插入 ≈ 故障后行数」校验 RPO/一致性（相对纯 snapshot delta） |
| Preflight | 实验启动前依赖与配置安全检查 |
| Ingest | 独立实验 JVM 向 UI 推送 metrics / experiment state 的 HTTP 协议 |
| L0 / L1 / L2 | 测试分层：单元 / Failsafe 编排冒烟 / 可选真实 Chaos |

## 关联文档与代码入口

| 文档 / 入口 | 说明 |
|-------------|------|
| [`ARCHITECTURE.md`](ARCHITECTURE.md) | 模块布局与实验生命周期（代码注释权威源） |
| [`LICENSING.md`](LICENSING.md) | Apache 2.0 声明 + TPC-C 驱动 GPLv2 渊源口径 |
| [`BUILDING.md`](BUILDING.md) / [`CONTRIBUTING.md`](CONTRIBUTING.md) | 构建、测试分层、提交规范 |
| `scripts/smoke-experiment.sh` | L1 冒烟一键入口（`mvn -Psmoke verify`） |
| `scripts/install-githooks.sh` | 可选 Conventional Commits commit-msg hook |
| 包 `com.github.habench.control.*` | 编排 / chaos / verify / preflight |
| 包 `com.github.habench.ui.*` | Jetty UI、鉴权、ingest、YAML 沙箱 |

---

# 需求与设计目标

## 需求概述

> **注意：** 改造前产品可跑通实验，但默认不安全、驱动 HA 能力不对等、失败静默、缺自动化真链路，难以作为可交付的 HA 验证平台。

核心痛点：

- UI 默认监听 `0.0.0.0`、API 无鉴权；`start-yaml` 可读任意路径
- 实时指标绑死同 JVM；无 UI 时无法分进程观测
- Sysbench 有 insert-HA，TPC-C / TSBS 对等能力缺失或不完整
- 驱动线程崩溃时编排可能仍报成功；TPC-C 缺产品级 schema bootstrap
- 仅有单元测试，缺 YAML→Orchestrator→JDBC 冒烟；样例/主题仍强绑定特定产品品牌

## 设计目标

| 优先级 | 目标 | 状态 |
|--------|------|------|
| P0 | UI 默认 loopback + token；YAML 路径沙箱；metrics/state ingest 解耦 | 已完成 |
| P1 | TPC-C / TSBS / Sysbench HA 对等（accounting、governor、verify） | 已完成 |
| P1 | 编排失败可见；TPC-C schema bootstrap；preflight 拒不安全记账表 | 已完成 |
| P2 | L1 冒烟（三驱动）+ Docker Chaos L2；去品牌化；UI 死页清理与 lazy charts | 已完成 |
| P2 | LICENSING 口径 + 可选 commit-msg hook（不改写历史） | 已完成 |

## 非目标

- 不改写已推送 git 历史中的裸 `fix` 提交
- 不在未咨询法务前宣称「整树已与 GPLv2 完全脱钩 / 已完成 relicensing」
- 不把完整 Go tsbs 套件或非 cpu-only TSBS 用例纳入本期
- 不把 ChaosBlade 真故障强制绑进默认 PR CI
- 不引入 Redis/Prometheus 等外置指标存储（保持自包含；ingest 即可）

---

# 设计概述

## 介绍

habench 是通用 JDBC HA / 负载工具：支持单节点或多节点目标库。运行模式：

| 模式 | 入口 | 说明 |
|------|------|------|
| UI 进程 | `Habench --serve` | Jetty + 可在进程内启实验；默认 `127.0.0.1` |
| CLI 实验 | `Habench --experiment <yaml>` | 独立 JVM；可向 `HABENCH_UI_URL` ingest |

负载类型由 `driver.type` 选择：`tpcc` / `sysbench` / `tsbs`。

## 总体架构

包布局与实验状态机见下；权威细节以 [`ARCHITECTURE.md`](ARCHITECTURE.md) 为准。

```text
com.github.habench
├── bench.{tpcc,sysbench,tsbs,governor}
├── control.{orchestrator,chaos,ha,verify,preflight}
├── metric / report
└── ui（Jetty + React）
```

```text
YAML → Preflight → ExperimentOrchestrator
  PREPARING → WARMING_UP → STEADY → FAULT_INJECTING
  → DEGRADED → RECOVERING(RTO) → STEADY_POST → VERIFYING(RPO)
  → COMPLETED | FAILED（DriverStatus.FAILED）

CLI JVM --ingest--> UI Jetty
```

## 方案对比与分期

### 指标解耦方案对比

| 方案 | 做法 | 结论 |
|------|------|------|
| A 强制同进程 | 有 UI 必须经 UI 启实验 | 简单但 UI 挂则实验受影响 |
| B HTTP ingest | 实验进程 POST metrics/state | **已采用**：自包含且可分进程 |
| C 外置存储 | Redis / Prometheus | 过重，本期不做 |

### 测试分层

| 层 | 命令 | 环境 |
|----|------|------|
| L0 | `mvn test` | 无 DB，默认必绿 |
| L1 | `mvn -Psmoke verify` | Testcontainers PG / Docker |
| L2 | Docker Chaos IT；Blade 手工 | 可选，不绑默认 CI |

> **推荐：** 安全默认与沙箱 + ingest 解耦同期落地；测试坚持 L0 永远快、L1 有 Docker 才跑、L2 夜间/手工。

---

# 详细设计

## UI 安全与指标解耦

| 项 | 设计 |
|----|------|
| 绑定地址 | 默认 `127.0.0.1`；显式 `--bind 0.0.0.0` / `HABENCH_BIND` |
| 鉴权 | `--token` / `HABENCH_UI_TOKEN`；Bearer 或 `X-Habench-Token`；非 loopback 强制 token |
| YAML 沙箱 | 仅 `habench.run.dir` 或 `HABENCH_EXPERIMENT_ROOT` 内；禁 `..`；后缀 yaml/yml |
| Ingest | `POST /api/metrics/ingest`、`/api/experiments/ingest`；CLI 经 `UiIngestClient` 推送 |

```bash
# 默认仅本机
./runUIServer.sh
# 开放绑定必须带 token
HABENCH_BIND=0.0.0.0 HABENCH_UI_TOKEN=secret ./runUIServer.sh
```

## 多驱动 HA 对等

| 驱动 | Accounting | Governor | Verify |
|------|------------|----------|--------|
| Sysbench | insert-only 记账 | TPS | `post ≈ baseline + accounted` |
| TPC-C | `TpccAccounting`（history / oorder / order_line） | NOPM/TPS | `accountingHa` + 安全默认表 |
| TSBS | 写窗口前打开记账；query suite | rows/s | 同 accounting；TDengine 为降级 SQL |

Legacy 路径仍可用 snapshot `maxRowDelta`；成功请求跌落由 `maxRpoRequests`（默认 -1 不强制）控制。

## 编排正确性与 Preflight

- **Driver 失败可见：** `jTPCC` 崩溃置 `DriverStatus.FAILED`；Orchestrator 遇 FAILED 使实验失败，不再假成功
- **Schema bootstrap：** 产品路径 `TpccSchemaBootstrap` + `driver.prepareSchema`（UI 可勾选），非仅 smoke 专用
- **Preflight：** 拒绝不安全 TPC-C accounting 表；UI 默认 `bmsql_history` / `bmsql_oorder` / `bmsql_order_line`
- Oracle / PG stored-proc 应用路径已挂钩 `TpccAccounting`

## Chaos 与冒烟分层

| 层 | 覆盖 | 实现 |
|----|------|------|
| L0 | verify / preflight / accounting / UI auth 等；Sysbench/TPC-C+HA 多库 + TSBS KaiwuDB/TDengine fixture | Surefire `*Test`（含 `SysbenchVendorHaSmokeTest` / `TpccVendorHaSmokeTest` / `TsbsVendorSmokeTest`） |
| L1 | Sysbench / TPC-C / TSBS noop 全流程 + accounting smoke | `ExperimentOrchestratorSmokeIT` + Testcontainers PG |
| L2 | 真实 docker stop/recover | `ChaosOrchestratorDockerIT` |
| L2+ | ChaosBlade | 手工 profile；无自动 IT（本期边界） |

```bash
mvn -Dskip.ui=true test
mvn -Dskip.ui=true -Psmoke verify
# 或
./scripts/smoke-experiment.sh
```

## UI 清理与去品牌化

- 删除死页：`MetricsPage` / `LoadPage` / `BenchmarkPage`；删除 `TsbsBinaryResolver`
- Experiment Config 拆分为多 section 组件；Overview lazy-load charts（webpack async splitChunks）
- 样例 profile / compose / recover 脚本去 kwbase 品牌；docker 默认二进制 `./db`；中性 `docker-compose.sample-3node.yml`
- 主题 `kwbaseTheme` → `chartTheme`

## 许可与提交规范

| 项 | 做法 |
|----|------|
| 对外许可证 | 仓库声明 Apache 2.0（`LICENSE`） |
| 上游渊源 | 部分 TPC-C 驱动代码历史为 GPLv2；见 `NOTICE` / `LICENSING.md` |
| 增量代码 | HA 编排、Sysbench/TSBS、Chaos、UI 等按 Apache 贡献 |
| Commit 规范 | 今后 Conventional Commits；可选 `./scripts/install-githooks.sh` |
| 历史 | **不** rebase / filter-branch 清旧 `fix` |

> **风险：** 文档口径不替代法律意见；组合分发专有代码时需自行评估 GPLv2 衍生义务。

---

# 实施计划与验收

## 交付物

| 交付物 | 路径 / 命令 |
|--------|-------------|
| 单元 + 冒烟 | `src/test/java/.../smoke/*`；`-Psmoke` |
| Accounting / Schema | `TpccAccounting`、`TpccSchemaBootstrap`、`TsbsAccounting` |
| UI 安全 | `ApiAuthFilter`、`UiServerConfig`、`ExperimentPathResolver`、ingest servlets |
| 文档 | `ARCHITECTURE.md`、`LICENSING.md`、归档上游 Flask 教程 |
| 脚本 | `scripts/smoke-experiment.sh`、`scripts/githooks/commit-msg` |

## 验收标准

- [x] 默认 UI 仅本机可达；非 loopback 无 token 拒绝启动或强制鉴权
- [x] `file=/etc/passwd` 或 `../` 逃逸 → 400，实验不启动
- [x] CLI 可向 UI ingest，无需同 JVM 即可看实时图
- [x] TPC-C / Sysbench / TSBS accounting HA 路径可用且 preflight 拒不安全表
- [x] 驱动崩溃 → 实验 FAILED
- [x] `mvn -Dskip.ui=true test` 保持快、不依赖 Docker
- [x] `mvn -Psmoke verify`（有 Docker）稳定绿；无 Docker 则 skip
- [x] 样例与默认二进制无强绑定产品品牌名
- [x] LICENSING 可读；新提交可用 hook 约束

## 剩余与后续

| 项 | 说明 |
|----|------|
| ChaosBlade 自动 IT | 仍靠手工 profile / `SMOKE_CHAOSBLADE` |
| TPC-C accounting 专用冒烟 | 现有 Sysbench accounting IT；TPC-C 端到端更重，可选补 |
| TSBS 完整套件 | 仍 cpu-only；TDengine query 为简化 SQL |
| UI snapshot.tables 表单编辑 | 默认值已正确，表单未必可改列表 |
| 工程收尾 | 推送远程 / 开 PR（视网络与凭据） |

---

# 风险与约束

- **许可：** Apache 声明与 GPLv2 渊源并存；再分发需法务评估
- **TSBS：** 产品边界为 cpu-only + 目标库差异（TDengine 降级）
- **冒烟：** L1 依赖 Docker API；环境无 Docker 时 skip 而非红
- **Chaos：** 真实杀进程/停容器有破坏性，仅 L2 / 手工
- **品牌中性：** 样例可覆盖镜像名，内部仍可能出现可覆盖的厂商 wire 细节

---

# 附录

```bash
# 单元
mvn -Dskip.ui=true test
# 冒烟（需 Docker）
mvn -Dskip.ui=true -Psmoke verify
./scripts/smoke-experiment.sh
# 可选 hook
./scripts/install-githooks.sh
```

| 配置键 | 含义 |
|--------|------|
| `verify.accountingHa` | 启用行账 HA 校验 |
| `verify.maxRowDelta` / `maxRpoRequests` | 行差容差 / 请求跌落阈值 |
| `driver.prepareSchema` | TPC-C 产品侧建表 |
| `chaos.mode` | `noop` / `docker` / `chaosblade` / `command` |
| `HABENCH_UI_URL` | CLI ingest 目标 |
| `HABENCH_EXPERIMENT_ROOT` | YAML 沙箱根 |

工作清单 3–14（accounting 默认、stored-proc 挂钩、schema bootstrap、FAILED 编排、TDengine 文档、dockerInitBinary、Docker IT、query/accounting smoke、死代码清理、lazy charts、ARCHITECTURE 用语）均已在分支 `harden/ha-platform-correctness-smoke` 落地。
