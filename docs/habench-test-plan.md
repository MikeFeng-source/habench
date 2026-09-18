# habench 测试步骤文档

面向实验室 / 验收的可执行测试计划，覆盖**功能、准确性、发压稳定性、故障注入**等。  
架构与字段口径见 [ARCHITECTURE.md](ARCHITECTURE.md)、[habench-platform-spec.md](habench-platform-spec.md)。

| 项 | 说明 |
|----|------|
| 适用版本 | 当前仓库 `target/habench.jar`（改代码后需 `mvn -Dskip.ui=true -DskipTests package`） |
| 工作目录 | 实验一律在 `target/run` 下执行 |
| 配置生成 | `.cursor/skills/habench-generate-config/scripts/generate_experiment.py` |
| 报告生成 | `.cursor/skills/habench-ha-report/scripts/generate_ha_report.py` |
| 节点脚本 | `scripts/ha-node/` + `install_bundle.py` |

---

## 0. 测试环境与分级

### 0.1 环境清单

| 角色 | 要求 |
|------|------|
| 压测机 | JDK 11+、Maven、本仓库已 `package`；可选 UI `:8080` |
| 目标库 | 单节点或 3 节点 JDBC（TiDB / OceanBase / KaiwuDB / PostgreSQL 等） |
| HA 节点 | SSH（常见 `root@host -p 2233`）；`/data/fyx/habench/` 已装 inject/recover + `node.env` |
| Chaos | TiDB/OB：节点脚本；KaiwuDB：节点上 `blade` 可用 |

### 0.2 测试分级

| 级别 | 目的 | 是否杀进程 | 典型时长 |
|------|------|------------|----------|
| **L0** | YAML / fixture 解析与契约 | 否 | 分钟级 |
| **L1** | 本地 noop 全流程（Docker/PG） | 否（noop） | 数分钟 |
| **L2** | 真实库发压（无故障 / noop） | 否 | 10–30 min |
| **L3** | 真实 HA 故障注入 + 对账 | **是** | 15–120 min |

执行前确认：L3 会远程 kill DB 进程，仅在可恢复的实验室集群上跑。

---

## 0.3 CI 门禁（可自动化，不装库）

仓库入口脚本：**不需要**安装 / 启动真实数据库；覆盖 RPO 语义、accounting、YAML 契约、厂商 HA fixture。

```bash
# 默认 PR / push 门禁（推荐）
./scripts/ci-gate.sh

# 全量单元测试
./scripts/ci-gate.sh --all-unit

# 另加 L1（Testcontainers PG / SMOKE_JDBC_URL，可选）
./scripts/ci-gate.sh --with-l1-smoke

# 仅 L0 fixture + node.env 引号检查
./scripts/ci-gate.sh --l0-only
```

| 门禁步骤 | 内容 | 是否连真实库 |
|----------|------|--------------|
| HA/RPO 单测 | `ConsistencyVerifierTest`（含 per-fault missing）、`HaInsertAccountingTest`、`ExperimentYamlRpoConfigTest`、`RecoveryDetectorTest` 等 | 否 |
| L0 fixture | Sysbench/TPC-C HA + TSBS vendor YAML 加载与计划解析 | 否（假主机） |
| `check_ha_node_env_quoting.py` | `HAB_ROOTS` 必须可 `source`（防 inject exit 127） | 否 |
| package | jar 含 `rpoSettleSec` / `rpoWindow` | 否 |
| `--with-l1-smoke` | noop 全流程（需 Docker 或 `SMOKE_JDBC_URL`） | 仅临时 PG |

GitHub Actions：`.github/workflows/ci-gate.yml`（push/PR 跑默认 gate；workflow_dispatch 可选 `--all-unit` / `--with-l1-smoke`）。

**实验室 Docker 门禁（联通冒烟，非性能报告）**：见 [GATE-DOCKER.md](GATE-DOCKER.md)。  
Runner=`kaiwu_dev`；旁挂 PG/MySQL/TDengine（可选 TiDB/OceanBase）；KaiwuDB 用现网 JDBC。入口：`./scripts/gate/run-lab-gate.sh`。

**CI 明确不覆盖（仍属实验室 L3）**：真实 kill 进程、业务 RTO 实测、跨机 SSH inject。这些用 §7 验收套件人工 / 专用 runner。

---

## 1. 构建与基线冒烟（每次发版 / 改代码后）

### 1.1 构建

```bash
cd <repo>
mvn -Dskip.ui=true -DskipTests package
# 或含 UI：./scripts/build.sh
ls -la target/habench.jar target/run/runExperiment.sh
```

**通过标准**

- 产出 `target/habench.jar`、`target/run/`
- `runExperiment.sh` 可执行；若配置含 `phases.rpoSettleSec`，jar 内须有 `PhaseConfig.setRpoSettleSec`（脚本会自检）

### 1.2 L0 契约冒烟

```bash
./scripts/smoke-experiment.sh --l0-only
# 等价：
# mvn -Dskip.ui=true -Dtest=SysbenchVendorHaSmokeTest,TpccVendorHaSmokeTest,TsbsVendorSmokeTest test
```

**通过标准**：Surefire 全绿（不连真实集群）。

### 1.3 L1 集成冒烟（可选，需 Docker 或 `SMOKE_JDBC_URL`）

```bash
./scripts/smoke-experiment.sh
# 或：mvn -Dskip.ui=true -Psmoke verify
```

**通过标准**：Sysbench / TPC-C / TSBS + `chaos.mode: noop` → `COMPLETED`；无 Docker 且无 JDBC URL 时 IT **skip 而非 fail**。

### 1.4 单元测试（准确性相关）

```bash
mvn -Dskip.ui=true -Dtest=ConsistencyVerifierTest,HaInsertAccountingTest test
```

**通过标准**：含 per-fault RPO、insert-HA missing-rows 语义用例通过。

---

## 2. 功能测试

### 2.1 三驱动可启动（L2，建议每库各一场短测）

| 编号 | 场景 | 配置要点 | 操作 | 期望 |
|------|------|----------|------|------|
| F-01 | Sysbench | `driver.type: sysbench`，`chaos.mode: noop` 或 `enabled: false`，时长 5–10m | `./runExperiment.sh <yaml>` | `COMPLETED`；有 TPS 日志 |
| F-02 | TPC-C | `driver.type: tpcc`，schema 已备或 `prepareSchema`；noop | 同上 | `COMPLETED`；NOPM/TPS 有值 |
| F-03 | TSBS | `driver.type: tsbs`，写窗口完成 | 同上 | `COMPLETED`；行数增长合理 |

```bash
cd target/run
./runUIServer.sh   # 另开终端，可选
./runExperiment.sh ../../generated/<your-noop>.yaml
```

**通过标准**

- 相位：`PREPARING → WARMING_UP → STEADY → … → VERIFYING → COMPLETED`
- UI（若启动）可看到实验状态与 TPS 曲线（ingest）
- `target/run/experiments/<id>/report.json` 落盘

### 2.2 Preflight（连接 / SSH）

| 编号 | 用例 | 操作 | 期望 |
|------|------|------|------|
| F-10 | 错误密码 | YAML `password: ""` 或错密 | preflight **失败**，不启负载；日志含 `Access denied` / `using password: NO` |
| F-11 | 正确 JDBC | 正确 user/password/endpoints | `Preflight database OK` × N |
| F-12 | HA SSH | `bladeTargets` 可达 | `Preflight SSH OK`；injectCommand 存在时跳过 blade 二进制检查 |

### 2.3 多端点与策略

| 编号 | 用例 | 配置 | 期望 |
|------|------|------|------|
| F-20 | round-robin | `connectionStrategy: round-robin`，≥2 节点 | preflight load-balance OK；发压可连多节点 |
| F-21 | 单点宕机后业务续跑 | L3 杀一节点 | 存活节点上仍有成功事务（允许错误飙升后回落） |

### 2.4 配置生成器

```bash
python3 .cursor/skills/habench-generate-config/scripts/generate_experiment.py \
  --db oceanbase --endpoints 'h1:2881,h2:2881,h3:2881' \
  --duration 15m --scene sysbench --ha true \
  --ssh-port 2233 --password '<real>' \
  --write-ha-node-bundle generated/ha-node-bundle/oceanbase \
  -o generated/experiment-sysbench-oceanbase-ha-acceptance-15m.yaml
```

**通过标准**

- YAML 含 `verify.rpoWindow: per-fault`、`phases.rpoSettleSec`、`injectCommand`/`recoverCommand` 脚本路径
- `node.env` 中含 `;` 的值（如 `HAB_ROOTS`）必须带引号（`shlex.quote`），否则 `source` 会 exit 127

### 2.5 UI 最小功能

| 编号 | 操作 | 期望 |
|------|------|------|
| F-30 | `./runUIServer.sh`，打开 `http://127.0.0.1:8080` | 页面可开；`/api/experiments/status` 返回 JSON |
| F-31 | CLI 实验 + UI 已起 | 日志 `UiIngestClient pushing…`；实验页有实时 TPS |

---

## 3. 准确性测试（RTO / RPO / Verify）

### 3.1 口径速查（验收时对照报告）

| 指标 | 含义 | 注意 |
|------|------|------|
| **业务 RTO** | inject → 发压端 TPS 回到恢复带（最差一轮） | inject 后**不**主动 soft-reconnect；RTO=0 ≠ 未杀机 |
| **节点重启耗时** | recoverCommand 开始 → 进程/端口存活 | 与业务 RTO 独立 |
| **RPO（缺失行）** | `max(0, baseline + accounted − post)` | **不是** accounted 总量 |
| **per-fault 窗口** | 每轮 inject 前开窗，恢复+settle 后关窗 | 默认；避免整场数小时漂移 |
| **full 窗口** | `verify.rpoWindow: full` | 长 HA 易漂，仅对照用 |

### 3.2 Accounting HA（无故障 / noop）

| 编号 | 步骤 | 期望 |
|------|------|------|
| A-01 | Sysbench insert-only + snapshot `sbtest1..4` + `accountingHa: true`，chaos noop，5–10m | verify **通过**；`rpo_requests`（missing）≈ 0（≤ `maxRowDelta`） |
| A-02 | 人为改小 `maxRowDelta: 0` 且制造不一致（可选单元测代替） | verify **失败**且 message 含表名 / delta |
| A-03 | TPC-C + `accountingHa: true` + 安全表（history/oorder/order_line） | preflight 通过；对账路径走 insert-HA |
| A-04 | 故意配置不安全 snapshot 表 | preflight **拒绝** |

### 3.3 Per-fault RPO（L3，必测）

配置要点：

```yaml
phases:
  rpoSettleSec: 15
  quiesceBeforeFault: false
verify:
  accountingHa: true
  rpoWindow: per-fault
  maxRowDelta: 2
chaos:
  cycleCount: 3          # 验收建议固定轮次
  cycleIntervalSec: 180
```

| 编号 | 检查项 | 期望 |
|------|--------|------|
| A-10 | 日志 | 每轮有 `open per-fault RPO window` / `fault-window RPO cycle=N … missing=…` |
| A-11 | API / report | `report.rpo_window=per-fault`；`fault_rpo_samples` 条数 = 成功关窗轮次数 |
| A-12 | 汇总 | `rpo_requests` = 各轮 missing 的**最差**；`accounted_inserts` = 各轮短窗口之和 |
| A-13 | verify | 每轮 `absDelta ≤ maxRowDelta` 则通过 |

报告生成：

```bash
python3 .cursor/skills/habench-ha-report/scripts/generate_ha_report.py \
  --ui-url 'http://127.0.0.1:8080/#/experiment' \
  -o generated/reports/ha-acceptance.md
```

报告 §5.1 应同时有业务 RTO 与节点重启；§5.2 应有 per-fault 说明与各轮明细。

### 3.4 RTO 语义抽检

| 编号 | 现象 | 判读 |
|------|------|------|
| A-20 | 杀机后 TPS 明显下跌再回升 | `cycle_rto_ms` > 0；与时间线 inject/recover 对齐 |
| A-21 | 杀机但业务 RTO=0 | 查节点重启耗时 + TPS 图；可能无跌落或发压已挂，**勿写「未切换」** |
| A-22 | 多轮 | 报告主 RTO = 最差一轮；`cycle_rto_ms` 长度 = 轮次数 |

---

## 4. 发压稳定性测试

### 4.1 稳态吞吐（无故障）

| 编号 | 配置 | 操作 | 期望 |
|------|------|------|------|
| S-01 | governor `targetTps` 适中（如 200），时长 ≥ 10m，chaos 关 | 观察日志 TPS / UI 曲线 | 过 warmup 后波动可控；无持续掉零；`total_errors` 不单调狂涨 |
| S-02 | 提高 `threads` / 目标 TPS | 对比 CPU/延迟 | 错误率上升可接受范围内；进程不 OOM、编排不无故 FAILED |

记录：avg / min / max TPS、错误总数、是否触发 governor 调节日志。

### 4.2 故障窗口内连续性（L3）

| 编号 | 期望 |
|------|------|
| S-10 | 默认 `quiesceBeforeFault: false`：inject 期间仍有发压（除 per-fault 开窗短暂 quiesce） |
| S-11 |  sticky 连接报错后能重连到存活节点；**不应**整场卡死在死节点直至超时结束 |
| S-12 | 黑名单 / connectTimeout（如 2s）生效：日志可见 blacklist，而非长时间挂死 |
| S-13 | recover 后 TPS 能回到稳态带（在 `recoveryTimeoutSec` 内） |

### 4.3 Schema / 长稳注意

| 编号 | 项 | 说明 |
|------|----|------|
| S-20 | `recreateSchema: true` | 每场重建表；验收可开，长稳可关以免 DDL 成本 |
| S-21 | OceanBase/TiDB | 确认密码、租户用户（如 `root@sys`）写入 YAML，勿空密码 |

---

## 5. 故障注入测试

### 5.1 前置：节点脚本

```bash
python3 scripts/ha-node/install_bundle.py \
  --bundle generated/ha-node-bundle/<db> \
  --remote-dir /data/fyx/habench \
  --ssh-user root --ssh-port 2233
```

**冒烟（不要误杀整场时先 source 检查）**

```bash
ssh -p 2233 root@<host> 'set -euo pipefail; . /data/fyx/habench/node.env; echo ROOTS_LEN=${#HAB_ROOTS}'
# 若 HAB_ROOTS 含分号却无引号 → source 会 exit 127（已修复生成器，旧 env 需重装）
```

### 5.2 注入模式矩阵

| 编号 | 模式 | 步骤 | 期望 |
|------|------|------|------|
| C-01 | `noop` | HA 相位开、mode noop | 有 inject 时间戳；合成恢复；不杀进程 |
| C-02 | `command` | 配置本机安全 echo 命令 | exit 0；编排继续 |
| C-03 | `docker` | sample compose 可用时 | 停/启容器；可选 autoDestroy |
| C-04 | `chaosblade` + injectCommand | Sysbench HA YAML，`cycleCount: 3` | 每轮 inject/recover 成功；见下表 |

### 5.3 真实杀进程验收（L3 核心）

推荐验收配置示例：`generated/experiment-sysbench-oceanbase-ha-acceptance-15m.yaml`（或同结构 TiDB/KaiwuDB）。

| 编号 | 检查 | 期望 |
|------|------|------|
| C-10 | inject | 日志 `injectCommand ok`；目标机 `observer`/`tidb-server`/`kwbase` 短暂消失 |
| C-11 | recover | `recoverCommand` 成功；端口监听恢复；`cycle_node_restart_ms` 有值 |
| C-12 | 失败可见 | 脚本不存在 / env 坏 → **FAILED** 且 message 含 exit code（如 127），不得静默 COMPLETED |
| C-13 | 多轮 | `cycleCount: 3` 时完成 3 轮或明确失败；目标选择 `random` 时可覆盖不同节点 |
| C-14 | 清理 | 实验结束后集群三节点均存活，可 JDBC 连接 |

单节点手工演练（可选，注意恢复）：

```bash
ssh -p 2233 root@10.110.105.76 'bash /data/fyx/habench/oceanbase-inject.sh'
ssh -p 2233 root@10.110.105.76 'bash /data/fyx/habench/oceanbase-recover.sh'
```

### 5.4 与业务语义对齐（回归防呆）

| 编号 | 项 | 期望 |
|------|----|------|
| C-20 | inject 后不主动 soft-reconnect | 代码路径 / 日志无「全员 evacuate」；仅错误驱动重连 |
| C-21 | 不以 chaos 主机 denylist「刷」RTO | 不靠剥离 URL 存活节点伪装瞬时恢复 |

---

## 6. 报告与可观测性

| 编号 | 步骤 | 期望 |
|------|------|------|
| R-01 | 实验 COMPLETED/FAILED 后拉报告 | md 含摘要、RTO/RPO、chaos、时间线 |
| R-02 | Insert HA | 有 accounted / missing /（若有）fault 各轮表 |
| R-03 | 落盘 | `experiments/<id>/report.json`；建议含 `cycle_rto_ms`、`cycle_node_restart_ms`；新版本应含 `fault_rpo_samples` |

```bash
python3 .cursor/skills/habench-ha-report/scripts/generate_ha_report.py \
  --ui-url 'http://127.0.0.1:8080/#/experiment'
```

---

## 7. 推荐验收套件（半日可跑完）

按顺序执行，全部勾选即视为本轮平台验收通过。

| 序 | 级别 | 用例集合 | 预估 |
|----|------|----------|------|
| 1 | L0+单元 | §1.2 + §1.4 | 5–15 min |
| 2 | L1 | §1.3（有 Docker 时） | 10–20 min |
| 3 | L2 功能 | F-01（Sysbench noop 10m）+ F-10/F-11 | 15 min |
| 4 | L2 准确 | A-01 accounting noop | 10–15 min |
| 5 | L3 HA | C-04/C-10–C-14 + A-10–A-13 + S-10–S-13（15m×3 轮） | 20–40 min |
| 6 | 报告 | R-01–R-03 | 5 min |

**OceanBase 快速开跑示例**

```bash
# 1) 装节点脚本（环境变更后必做）
python3 scripts/ha-node/install_bundle.py \
  --bundle generated/ha-node-bundle/oceanbase \
  --remote-dir /data/fyx/habench --ssh-user root --ssh-port 2233

# 2) 确认 jar 为新包
mvn -Dskip.ui=true -DskipTests package

# 3) 跑验收 YAML（确认 password 非空）
cd target/run
./runExperiment.sh ../../generated/experiment-sysbench-oceanbase-ha-acceptance-15m.yaml
```

---

## 8. 缺陷分级建议

| 级别 | 示例 |
|------|------|
| P0 | preflight 过了但空密码仍连上；HA FAILED 报成 COMPLETED；对账把 accounted 当 RPO |
| P1 | per-fault 窗口未开仍跑满场对账；inject exit 127（脚本/env）；业务 RTO 与节点重启未区分 |
| P2 | SLF4J binding 告警；governor 达不到 targetTps；UI ingest 偶发延迟 |
| P3 | 文案 / 示例 YAML 缺省密码提醒 |

---

## 9. 常见失败速查

| 现象 | 原因 | 处理 |
|------|------|------|
| `Unable to find property 'rpoSettleSec'` | 旧 jar | `mvn -Dskip.ui=true -DskipTests package` 后重跑 |
| `Access denied … (using password: NO)` | YAML 空密码 | 写入真实 password（如实验室 OB） |
| `injectCommand failed (exit 127)` 且脚本存在 | `node.env` 中 `HAB_ROOTS=a;b;c` 未引号 | 重生成 bundle + `install_bundle.py` |
| `injectCommand failed (exit 127)` 且无目录 | 未安装节点脚本 | `install_bundle.py` |
| 业务 RTO=0 但杀过机 | 无 TPS 跌落 / 检测超时语义 | 看 `cycle_node_restart_ms` 与 TPS 图 |

---

## 10. 记录模板（可复制）

```text
日期：
分支 / jar 时间：
目标库 / 版本 / 节点：
YAML：
级别：L0 / L1 / L2 / L3

结果：
- 功能：PASS/FAIL（用例号）
- 准确性：RTO=… ms；node_restart=…；rpo_missing=…；verify=…
- 稳定性：稳态 TPS≈…；故障期错误行为：…
- 故障注入：轮次=…；目标主机=…；recover=…

问题单：
附件：report.md / experiments/<id>/
```

---

## 相关文档

- [BUILDING.md](BUILDING.md) — 构建与 smoke 入口  
- [ARCHITECTURE.md](ARCHITECTURE.md) — 生命周期、RTO/RPO  
- [habench-platform-spec.md](habench-platform-spec.md) — 功能规格  
- [CONTRIBUTING.md](CONTRIBUTING.md) — L0/L1 与提测约定  
- `scripts/ha-node/README.md` — 节点 inject/recover  
