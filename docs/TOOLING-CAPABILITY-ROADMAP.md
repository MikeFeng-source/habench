# habench 工具能力评估与完善计划

> 评估基线：当前仓库 habench（JDBC 多场景发压 + HA/一致性编排）  
> 评估日期：2026-08-03  
> 目标范围：计划覆盖的数据库 × 业务场景 × 测试目标矩阵  
> 规则真源：[`config/db-capabilities.yaml`](../config/db-capabilities.yaml)

---

## 0. 当前应优先做什么（执行清单）

**一句话：** P0-1（硬约束规则）已基本落地；接下来优先把 **五库 HA 可重复交付** 和 **运维启停门禁** 做完，再开 P1（压缩对比 / 时序补齐 / JMeter）。

| 顺序 | 项 | 状态 | 本周建议动作 |
|:----:|----|:----:|--------------|
| 1 | P0-1 口径 + `db-capabilities` | **已完成** | 保持：生成配置 / HA 脚本走校验；新增库先改 YAML |
| 2 | **P0-2 五库 HA 模板**（KW/TiDB/YB/OB/CRDB × node-process + network） | 进行中 | 冒烟：`./scripts/ha-node/smoke-ha-template-loop.sh`（见 `generated/compare/sysbench-ha-smoke/`）；先 `--dry-run`，再默认 kill，再 `--with-experiment` |
| 3 | **P0-5 运维门禁**（已有 8 库 restart 小节 + 与 ha-node 交叉核对） | 待做 | 与 P0-2 并行；迁环境可复现 |
| 4 | P0-4 单机库不进正式 HA 套件 | 部分完成 | 扫一遍 `generated/compare/*ha*`，确认无 PG/MySQL 正式 HA |
| 5 | P0-3 openGauss 启停 + 冒烟（无 HA） | 可稍后 | 仅当近期要进关系性能对比时再做 |
| 6 | **P1-6 磁盘压缩对比 v1** | 待做 | P0-2/5 稳定后启动：占用采集 + 3 关系 + 2 时序样例 |
| 7 | P1-4 TDengine HA → P1-2/3 Influx/IoTDB → P1-1 JMeter | 待做 | 按「时序 HA → 时序竞品 → 自定义业务」 |
| 8 | P2 重工 / disk·power-off 故障 / P3 Jepsen | 靠后 | 主路径对外可讲清后再开 |

**刻意不作为当前工具主线（但仍须规划）：** Jepsen（产品战略 L2，见下）、重工场景加深、把 PostgreSQL 拉进 TSBS 正式对比、给单机库做正式 HA 报告。

**硬约束提醒（不变）：** HA=仅分布式；TSBS=仅时序库；RPO 会计≠Jepsen；磁盘压缩对比≠HA 磁盘延迟故障。

**报告数值诚实（已落地）：** `tps_series` 权威；禁止用 avg 填 peak；离线/对比报告拒不完整 `tps_stats`；`hab_report_l2_lite` 做 series↔stats 对齐（rel_tol 0.5%，有 series 必须有 stats）；对比表「仅成功」不被 raw series 覆盖；报告目录强制打包 `experiment.yaml`；formal 矩阵默认 `HABENCH_REPORT_FAIL_ON_ERROR=1`；skill 脚本 symlink 到 `scripts/ha-report/`（`check_skill_sync.sh`）；回归见 `scripts/ha-report/test_tps_stats_integrity.py`。

**产品战略对齐（2026-11-26）：** 站点总纲  
[`dbench.cn/docs/product-strategy.md`](../../dbench.cn/docs/product-strategy.md)  
要求规划时整体优先：证据同批导出、HA·RTO·RPO（L1）产品化、**Jepsen（L2）单独立项**（本文件 P3，禁止与 RPO 混称、禁止塞进 JDBC 发压主路径）。A8/A9 与故障类型补齐服务战略 E3。

---

## 1. 结论摘要

habench 已是一套可用的 **关系型/NewSQL 性能 + 稳定性 + HA（ChaosBlade）+ 插入会计一致性（RPO）** 平台。对计划矩阵中的 **KaiwuDB / TiDB / Yugabyte / OceanBase / CockroachDB / PostgreSQL / MySQL**，在 **TPC-C、sysbench** 上支持较完整；**TSBS** 已覆盖时序产品 **KaiwuDB、TDengine**（另有 PostgreSQL 实现，但按计划口径**不纳入时序对比矩阵**）。

**矩阵硬约束（计划口径）：**

1. **高可用测试仅针对分布式数据库**（KaiwuDB、TiDB、Yugabyte、OceanBase、CockroachDB、TDengine、IoTDB）。单机库（PostgreSQL、MySQL、InfluxDB、openGauss）只做性能/稳定性等，**不进入 HA 对比交付**。
2. **TSBS（及重工时序）仅针对时序数据库产品**（KaiwuDB、TDengine、InfluxDB、IoTDB）。纯关系库不纳入 TSBS 正式矩阵。

**工具范围补充（运维资产）：** 除发压与 HA 编排外，工具仓库内须**同步收录各目标库的安装部署、启动、重启、停止**（及必要时清空重建）命令与路径约定，作为可迁移的实验室资产，而非仅口头运维知识。

与目标矩阵相比，主要缺口集中在：

1. **自定义 JMeter** 业务场景（无 LoadDriver / 编排接入）
2. **事务/一致性正确性（Jepsen 类）**（当前「一致性」= 行数/插入会计 RPO，非线性一致性/隔离级别验证）
3. **InfluxDB、IoTDB** 时序目标（无 Loader，亦无启停手册；IoTDB 另缺分布式 HA）
4. **重工时序查询与 JMeter 跨库**（写入已有 TSBS `useCase=shig`：cnc/electmeter/tighten；JMeter plan 仍仅 KaiwuDB）
5. **openGauss** 实验室交付（配置生成有 preset，缺 props/**安装启停文档**/对比报告；单机 → 无 HA 要求）
6. 分布式库故障模型中 **磁盘延迟、节点断电** 自动化弱于节点进程/网络类
7. 运维命令集对计划 11 库尚未**全量对齐**（见 §3.6）；**TDengine 分布式 HA** 仍薄
8. **磁盘压缩对比**尚未产品化（注册表已声明；缺占用采集与跨库报告）

**建议策略：** 先把现有关系库矩阵、**运维启停资产**与 HA 故障类型做「可交付闭环」，再并行补齐时序目标、**磁盘压缩对比**与 JMeter，最后独立建设 Jepsen/事务正确性子系统（不宜强行塞进现有 JDBC 发压路径）。

---

## 2. 目标矩阵回顾

### 2.1 计划数据库

| 数据库 | 形态 | 模型 | HA 范围内？ | TSBS/时序场景范围内？ |
|--------|------|------|:----------:|:---------------------:|
| KaiwuDB | 分布式 | 时序 + 关系 | 是 | 是 |
| TiDB | 分布式 | 关系 | 是 | 否 |
| Yugabyte | 分布式 | 关系 | 是 | 否 |
| OceanBase | 分布式 | 关系 | 是 | 否 |
| CockroachDB | 分布式 | 关系 | 是 | 否 |
| PostgreSQL | 单机 | 关系 | **否** | **否** |
| MySQL | 单机 | 关系 | **否** | **否** |
| TDengine | 分布式 | 时序 | 是 | 是 |
| InfluxDB | 单机 | 时序 | **否** | 是 |
| IoTDB | 分布式 | 时序 | 是 | 是 |
| openGauss | 单机 | 关系 | **否** | **否** |

**口径：**

- **HA** = 仅分布式库；单机库可保留启停文档与性能/稳定性压测，但不作为 HA/RTO 对比对象。
- **TSBS / 重工** = 仅「满足时序数据库」的产品；不以「能跑 PG-wire TSBS」把纯关系库算进时序矩阵。

### 2.2 计划业务场景

| 类型 | 场景 | 适用库范围 |
|------|------|------------|
| 关系 | TPC-C、sysbench、自定义 JMeter | 关系能力库（含 KaiwuDB 关系侧） |
| 时序 | TSBS、重工场景 | **仅时序库**：KaiwuDB、TDengine、InfluxDB、IoTDB |

### 2.3 计划测试目标

| 目标 | 说明 | 适用库范围 |
|------|------|------------|
| 性能测试 | 吞吐、延迟、可对比 | 全计划库（按场景匹配） |
| 稳定性测试 | 长稳、错误率、资源行为 | 全计划库 |
| 高可用测试 | 故障注入 + RTO（可与一致性结合） | **仅分布式库** |
| 一致性测试 | 与 HA 结合；当前产品语义偏 RPO/会计 | 优先随 HA（分布式） |
| 事务测试（Jepsen） | 隔离/线性一致性等正确性 | 优先分布式关系/NewSQL |
| **磁盘压缩对比** | 同场景同规模下数据目录占用 / 压缩比 | **全计划库**（与 HA「磁盘延迟」故障无关） |

磁盘压缩对比交付物建议：

1. 注册表声明算法与数据路径（`config/db-capabilities.yaml` → `disk_compression`）
2. 加载固定规模数据后采集占用（多节点则按节点汇总）
3. 可选：压缩开 vs 关（或不同算法）对照
4. 跨库 compare 报告（关系套件 / 时序套件分列，勿混场景）

### 2.4 运维资产要求（与发压同级）

计划矩阵中的**每一个数据库**，工具内均需可查、可复制：

| 类别 | 最低交付物 |
|------|------------|
| 安装 / 部署 | 布局路径、依赖、初始化步骤（可迁环境） |
| 启动 | 集群级与节点级 start 命令 |
| 停止 | 集群级与节点级 stop 命令 |
| 重启 | 明确 restart，或「stop → start」标准写法 |
| HA 恢复衔接 | **仅分布式库**：与 `scripts/ha-node/*-recover.sh` / `inject` 对齐的进程名与端口 |

故障注入：ChaosBlade；标准故障类型见 `.cursor/skills/habench-fault-types/`：`node-process` / `network` / `disk` / `power-off`。

---

## 3. 当前能力评估

### 3.1 平台能力总览

| 能力域 | 现状 | 成熟度 |
|--------|------|--------|
| 发压驱动 | `tpcc` / `sysbench` / `tsbs`（`DriverRegistry`） | 高 |
| 实验编排 | YAML + `ExperimentOrchestrator` + UI | 高 |
| 性能指标 | TPS、SQL 延迟、语句统计、时间线、对比报告 | 高 |
| 稳定性 | 长稳态/压测时长一等公民；无独立「浸泡产品」壳，能力靠 duration YAML | 中高 |
| HA / Chaos | `noop` / `command` / `docker` / `chaosblade`；业务 RTO + 节点重启耗时 | 高（进程/网络） |
| 一致性 | `ConsistencyVerifier` 插入会计 / 快照行数 → RPO | 中（非 Jepsen） |
| Jepsen / 事务正确性 | 无 | 无 |
| JMeter | 无 | 无 |
| 报告 / Console | HTML/MD 自动报告、`#/experiment`、对比套件 | 高 |
| 库运维命令收录 | 安装/部署/启停手册 + ha-node recover | 中高（8/11 库有正文；见 §3.6） |
| 磁盘压缩对比 | 注册表元数据已有；采集脚本 / compare 报告未建 | **低（计划新增）** |

架构入口：`docs/ARCHITECTURE.md`；产品入口：`docs/index.md`。

### 3.2 数据库 × 场景支持矩阵

图例：`Y` = 计划范围内已有证据；`P` = 计划范围内但证据不足；`—` = 计划范围内尚未支持；`n/a` = **按硬约束不在计划范围**（非缺口）。

| 数据库 | TPC-C | sysbench | TSBS | JMeter | HA | 备注 |
|--------|:-----:|:--------:|:----:|:------:|:--:|------|
| KaiwuDB | Y | Y | Y | — | Y | 关系 + 时序双栈 |
| TiDB | Y | Y | n/a | — | Y | 纯关系 → 不做 TSBS |
| Yugabyte | Y | Y | n/a | — | Y | 纯关系 → 不做 TSBS |
| OceanBase | Y | Y | n/a | — | Y | 纯关系 → 不做 TSBS |
| CockroachDB | Y | Y | n/a | — | Y | 纯关系 → 不做 TSBS |
| PostgreSQL | Y | Y | n/a | — | n/a | 单机关系；实现上有 TSBS loader，**正式矩阵不宣称** |
| MySQL | Y | Y | n/a | — | n/a | 单机关系 |
| TDengine | n/a | n/a | Y | — | P | 时序；分布式 HA 仍薄 |
| openGauss | P | P | n/a | — | n/a | 单机关系；缺 lab/启停 |
| InfluxDB | n/a | n/a | — | — | n/a | 单机时序；缺 Loader/启停 |
| IoTDB | n/a | n/a | — | — | — | 分布式时序；缺 Loader/启停/HA |

配置生成 preset 见 `.cursor/skills/habench-generate-config/reference.md`。

### 3.3 测试目标 × 覆盖情况

| 测试目标 | 覆盖情况 | 说明 |
|----------|----------|------|
| 性能测试 | **已覆盖** | 关系：TPC-C/sysbench；时序：TSBS（KaiwuDB/TDengine） |
| 稳定性测试 | **基本覆盖** | 长稳态/压测靠 YAML duration |
| 高可用测试 | **分布式主路径已覆盖** | KaiwuDB/TiDB/YB/OB/CRDB 强；TDengine/IoTDB 弱或无；**单机库不在范围** |
| 一致性测试 | **部分覆盖** | 随分布式 HA 的插入会计 RPO |
| 事务测试 Jepsen | **未覆盖** | 无 Jepsen 集成 |
| HA + 一致性结合 | **已覆盖（会计语义）** | 分布式库上 insert-only / TSBS write / TPC-C accountingHa |
| 磁盘压缩对比 | **部分覆盖（单库占用 + 报告）** | `collectHostMetrics` 采 du + 可选压缩比；跨库 compare 仍待 P1-6 |

### 3.4 故障注入能力

| 故障类型 ID | 含义 | 代码/脚本成熟度 |
|-------------|------|-----------------|
| `node-process` | 本机该库相关进程全部挂掉 | **高**（实验室默认；ha-node 多库脚本） |
| `network` | 机间延迟/丢包/丢流量 | **中高**（ChaosBlade catalog：delay/loss/drop/occupy） |
| `disk` | 本机磁盘延迟 | **低**（taxonomy 有定义；catalog 无一等公民 scenario） |
| `power-off` | 整机断电/重启 | **低**（依赖 IPMI/reboot 自定义 command；非内置场景） |

ChaosBlade 内置场景 ID（`ChaosScenarioCatalog`）：`kill-db-process`、`kill-process-by-pid/cmd`、`process-stop`、`network-*`、`cpu-fullload`。  
**适用对象：** 仅分布式库 HA 实验。

### 3.5 时序能力边界

- **计划 TSBS 目标库：** KaiwuDB、TDengine、InfluxDB（待建）、IoTDB（待建）
- 实现现状：`kaiwudb2.0`（及旧版本）、`TDengine`；另有 `postgresql` loader — **保留实现，但不作为时序竞品对比口径**
- use-case：**cpu-only**（正式 A7）与 **shig**（重工写入：cnc / electmeter / tighten，四库）；shig 暂不跑内置 cpu 查询族
- 纯关系库（TiDB/OB/YB/CRDB/PG/MySQL/openGauss）：**不做 TSBS 正式矩阵**（G6 不再列为缺口）

### 3.6 数据库运维命令收录（安装 / 启停）

**定位：** 与发压能力同属工具交付物。现有载体：

| 载体 | 内容 | 路径 |
|------|------|------|
| 实验室运维手册 | 安装布局、端口、账号、启停、清空重建 | `docs/lab-db-ops-runbook.md` |
| HA 迁移手册 | 五库日常启停速查 + recover 衔接 | `docs/ha-db-start-stop-migration.md` §6 |
| ha-node 脚本 | 故障后拉起（recover）与注入（inject） | `scripts/ha-node/` |

**计划库覆盖：**

| 数据库 | 安装/部署文档 | start | stop | restart 写法 | ha-node recover | 缺口 |
|--------|:-------------:|:-----:|:----:|:------------:|:---------------:|------|
| KaiwuDB | Y | Y | Y | 可推 | Y | — |
| TiDB | Y | Y | Y | 可推（tiup） | Y | — |
| OceanBase | Y | Y | Y | 可推（obd） | Y | — |
| CockroachDB | Y | Y | Y | 可推 | Y | — |
| Yugabyte | Y | Y | Y | 可推 | Y | — |
| PostgreSQL | Y | Y | Y | 可推 | n/a | 单机：无 HA recover 要求 |
| MySQL | Y | Y | Y | 可推 | n/a | 单机：无 HA recover 要求 |
| TDengine | Y | Y | Y | 可推 | P | 分布式：需补强 HA recover |
| openGauss | — | — | — | — | n/a | 单机：缺整章；无 HA 要求 |
| InfluxDB | — | — | — | — | n/a | 单机时序：缺整章；无 HA 要求 |
| IoTDB | — | — | — | — | — | 分布式时序：缺整章 + HA |

验收口径（每库一节建议统一小节）：`安装布局` → `初始化` → `启动` → `停止` → `重启` → `状态检查` →（分布式）`节点级启停` → `与 HA inject/recover 对照`。

---

## 4. 缺口分析（按影响排序）

| # | 缺口 | 影响的目标矩阵项 | 影响面 |
|---|------|------------------|--------|
| G1 | 无 JMeter 接入 | 自定义关系业务场景 | 无法覆盖客户真实 JDBC/HTTP 脚本 |
| G2 | 无 Jepsen/事务正确性 | 事务测试；部分「一致性」期望 | 无法宣称串行化/线性一致性结论 |
| G3 | 无 InfluxDB / IoTDB | 时序矩阵 | 缺 Loader + 启停；IoTDB 另缺分布式 HA |
| G4 | 重工查询 / 非 Kaiwu JMeter 仍薄 | 时序业务真实性 | 写入四库 `useCase=shig` 已可用 |
| G5 | openGauss 仅有 preset | 关系性能/稳定/启停 | 单机 → **不要求 HA** |
| G6 | （已取消） | — | 纯关系库不做 TSBS，不再追 MySQL-wire TSBS |
| G7 | disk / power-off 自动化弱 | **分布式** HA 覆盖面 | 勿与单机中断测试混淆 |
| G8 | TDengine HA 薄 | 分布式时序 HA | 时序侧 HA 证据不足 |
| G9 | 「一致性」语义易被误解 | 对外表述 | RPO 会计 vs Jepsen |
| G10 | 运维命令未覆盖全计划库 | 迁环境复现 | openGauss、Influx、IoTDB |
| G11 | 口径漂移风险 | 对外矩阵 | 避免把 PG TSBS、单机 kill 写成正式 HA/时序对比 |
| G12 | **无磁盘压缩对比流水线** | 存储效率对比 | 缺占用采集、压缩开/关对照、跨库 compare 报告 |

---

## 5. 完善计划与优先级

优先级定义：

- **P0**：阻塞「计划矩阵主路径可交付」或对外口径风险高  
- **P1**：补齐矩阵关键空缺、提升对比可信度  
- **P2**：增强深度与差异化  
- **P3**：长期/可选

### 5.1 P0 — 加固现有主路径（建议 2–4 周）

| 项 | 内容 | 验收标准 |
|----|------|----------|
| P0-1 | **口径固化**：RPO≠Jepsen；**HA 仅分布式**；**TSBS 仅时序库**；报告/生成器拒绝单机 HA、纯关系 TSBS 正式对比 | **已落地** `config/db-capabilities.yaml` + 生成器/预检/报告/CI |
| P0-2 | **分布式库故障模板**：kaiwudb/tidb/ob/crdb/yb（+ 规划 tdengine/iotdb）补齐 `node-process` / `network`；`disk`/`power-off` 各至少 1 套实验室方案 | 每分布式库 ≥2 类故障样例；断电≠只杀 SQL |
| P0-3 | **openGauss 冒烟 + 运维章节**（性能/稳定/启停；**不做 HA**） | runbook 新章节 + props + TPC-C/sysbench 短跑 |
| P0-4 | **单机库排除 HA 交付**：配置/UI/对比套件默认不生成单机 HA 报告；文档写明范围 | 无 PG/MySQL/Influx/openGauss 的「正式 HA 对比」产出 |
| P0-5 | **运维资产门禁**：8 库统一 restart；分布式库启停与 ha-node 交叉校验 | start/stop/restart 齐全；HA 五库与迁移手册 §6 一致 |

### 5.2 P1 — 扩展场景与时序矩阵（建议 4–8 周）

| 项 | 内容 | 验收标准 |
|----|------|----------|
| P1-1 | **JMeter LoadDriver 或外部 Runner** | YAML 可编排：启动/停止/采集 JMeter TPS/错误；时间线与 RTO 钩子可选对接 | 1 个自定义 JDBC 脚本端到端实验 |
| P1-2 | **InfluxDB：Loader + 安装启停章节** | `lab-db-ops-runbook` 收录安装/start/stop/restart；写入吞吐进入 `tsbs-write` 对比 |
| P1-3 | **IoTDB：Loader + 安装启停 + HA 骨架** | Loader + runbook；分布式 inject/recover 最小可跑 |
| P1-4 | **TDengine HA 最小闭环** | inject/recover + 1 次业务 RTO；与 runbook 对齐 |
| P1-5 | **TSBS use-case 扩展**（仅时序库） | **已落地** `tsbs.useCase=shig`（四库写入 cnc/electmeter/tighten）；查询族仍待 |
| P1-6 | **磁盘压缩对比 v1** | 按 `data_paths_hint` 采集占用；关系/时序两套 compare；报告含算法与路径；勿与 HA disk 故障混淆 | 至少 3 关系库 + 2 时序库样例报告 |

### 5.3 P2 — 重工场景与 HA 深度（建议 6–12 周，可与 P1 部分并行）

| 项 | 内容 | 验收标准 |
|----|------|----------|
| P2-1 | **重工时序场景 v1** | 写入：四库 `useCase=shig` 已可用；深化：领域查询、JMeter 非 Kaiwu 路径、对账按三表 | 场景文档 + 性能报告模板 |
| P2-2 | **disk 故障一等公民**（分布式 HA） | ChaosScenarioCatalog + YAML + 盘符约定 | 与 taxonomy `disk` 对齐 |
| P2-3 | **power-off 流水线**（分布式 HA） | IPMI/BMC 或受控 reboot；RTO 拆分上电 vs 业务恢复 | 报告字段固定 |
| P2-4 | **分布式 HA × 会计一致性矩阵** | 多分布式库 × 多故障；时序侧用 TSBS write，关系侧用 insert-only | 可重复 compare 报告 |

### 5.4 P3 — Jepsen / 事务正确性子系统（独立轨道，建议单独排期）

| 项 | 内容 | 说明 |
|----|------|------|
| P3-1 | **方案选型** | 复用 Jepsen（Clojure） vs 轻量 Elle/Knossos 风格 Java checker vs 调用外部 jepsen 作业 |
| P3-2 | **与 Habench 集成边界** | 建议：**编排层复用**（节点列表、故障注入、报告入口），**负载与判定独立**；不要把 Jepsen client 塞进 TPC-C Worker |
| P3-3 | **首批用例** | 单键读写线性一致性；后续再扩 list-append / 银行转账等 |
| P3-4 | **目标库优先级** | KaiwuDB → TiDB / Yugabyte / CockroachDB / OceanBase（分布式事务价值最高） |

> Jepsen 与现有「一致性=RPO」并存：报告中分章展示，禁止混称。

---

## 6. 建议路线图（阶段）

```text
阶段 A（P0）     硬约束口径（HA=分布式；TSBS=时序库）+ 故障模板 + openGauss 启停 + 运维门禁
    │
阶段 B（P1）     JMeter ‖ Influx/IoTDB ‖ TDengine HA ‖ 磁盘压缩对比 v1
    │
阶段 C（P2）     重工时序 v1 ‖ 分布式 disk/power-off（故障）‖ HA×RPO 矩阵
    │
阶段 D（P3）     Jepsen/事务正确性独立子系统
```

### 6.1 与「计划矩阵」的映射建议（近期可宣称范围）

**现阶段即可对外主打：**

- 关系性能 / 稳定：7 库（含单机 PG/MySQL）× TPC-C / sysbench  
- 时序性能：**仅** KaiwuDB / TDengine × TSBS（不宣称 PostgreSQL TSBS 对比）  
- HA + RPO：**仅**分布式关系库（KaiwuDB、TiDB、YB、OB、CRDB）+ ChaosBlade；TDengine HA 标建设中  
- 运维资产：8 库安装/启停已写入 `lab-db-ops-runbook.md`

**明确不在范围 / 建设中：**

- **不在 HA 范围：** PostgreSQL、MySQL、InfluxDB、openGauss  
- **不在 TSBS 范围：** TiDB、YB、OB、CRDB、PG、MySQL、openGauss  
- **建设中：** JMeter、重工、Influx/IoTDB、openGauss 正式对比、TDengine/IoTDB HA、**磁盘压缩对比流水线**、Jepsen、disk/power-off（故障）标准化  

> 注意：**磁盘压缩对比**（存储占用/压缩比）≠ HA 故障类型里的 **`disk`（磁盘延迟）**。

---

## 7. 资源与依赖提示

| 依赖 | 用途 |
|------|------|
| 实验室多节点集群 | 分布式库 HA（副本健康前置检查） |
| ChaosBlade + SSH/ha-node 包 | 故障注入与恢复 |
| IPMI/BMC（可选） | 真实 `power-off` |
| JMeter 发行版 / 脚本仓库 | 自定义业务 |
| Jepsen 运行时或 JVM checker | 事务正确性 |
| Influx / IoTDB 客户端依赖 | 进入 `pom.xml` 与 Loader SPI |
| 数据目录占用采集（du/SSH） | 磁盘压缩对比；路径见 `disk_compression.data_paths_hint` |

---

## 8. 参考路径

| 主题 | 路径 |
|------|------|
| 架构 | `docs/ARCHITECTURE.md` |
| 测试计划 | `docs/habench-test-plan.md` |
| 实验室启停 | `docs/lab-db-ops-runbook.md` |
| HA 迁移 | `docs/ha-db-start-stop-migration.md` |
| 报告 | `docs/EXPERIMENT-REPORT.md` |
| 故障类型 | `.cursor/skills/habench-fault-types/` |
| 配置生成 | `.cursor/skills/habench-generate-config/` |
| Chaos 场景 | `src/main/java/.../chaos/ChaosScenarioCatalog.java` |
| 驱动注册 | `src/main/java/.../bench/DriverRegistry.java` |
| TSBS 边界 | `generated/compare/tsbs-write/README.md` |

---

## 9. 修订记录

| 日期 | 说明 |
|------|------|
| 2026-08-03 | 初版：对照计划数据库/场景/测试目标完成能力评估与优先级路线图 |
| 2026-08-03 | 补充：明确「各库安装部署/启动/重启/停止」为工具内必需运维资产；增 §2.4 / §3.6 / G10 / P0-5 |
| 2026-08-03 | 补充硬约束：**HA 仅分布式库**；**TSBS/重工仅时序库**；矩阵改用 n/a；调整缺口与可宣称范围 |
| 2026-08-03 | 落地 `config/db-capabilities.yaml` + 生成器/预检/报告/CI 硬校验 |
| 2026-08-03 | 增加测试目标：**磁盘压缩对比**（全库；P1-6 / G12；注册表 `disk_compression`） |
| 2026-08-03 | 增 §0 当前优先执行清单；标注 P0-1 已完成 |
