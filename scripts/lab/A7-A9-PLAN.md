# A7–A9 后续矩阵计划

接在 **A1–A6**（关系型压力 / 长稳）与 **P1**（TSBS 三库读写正式化）之后。  
范围与验收口径如下。**A7 已接线**（`run-a7.sh` / `run-a-suite.sh --suite a7` + 再生 YAML）；A8/A9 仍待落地。

| Suite | 名称 | 时长 | 库范围（摘要） | HA | 对账 |
|-------|------|------|----------------|----|------|
| **A7** | 时序场景测试 | 按场景（见下） | **4 时序**：IoTDB / KaiwuDB / InfluxDB / TDengine | 否 | 写路径建议开 accounting |
| **A8** | 高可用一致性测试 | **1h** / 库 | **分布式**（时序 + 关系）：IoTDB、TDengine、OceanBase 等 | **是** | **必须** |
| **A9** | 长时间稳定性 + 高可用 | **8h** / 库 | **A7∪A8 全库** | 能 HA 的开 HA | 必须 |

依赖：`config/db-capabilities.yaml`（HA 仅 `topology=distributed`；TSBS 正式仅 timeseries）。

---

## 总序建议

```text
… → A6（7 库 sysbench 8h）→ P1（TSBS KW/TD/IoTDB 读写正式）
  → A7（四时序场景）→ A8（分布式 HA+对账 1h）→ A9（全库 8h 稳+HA）
```

| 前置 | 原因 |
|------|------|
| P1 / IoTDB 写读冒烟 | A7 正式对比与 IoTDB 进矩阵 |
| IoTDB / TDengine HA inject-recover bundle | A8/A9 时序 HA |
| 对账默认开（snapshot + accountingHa / insert-only） | A8/A9 验收「一致性」而非仅 RTO |
| A6 与 75 长跑错峰 | 避免同机资源与 jar 覆盖冲突 |

---

## A7 — 时序场景测试

### 定位

| 项 | 定义 |
|----|------|
| **目标** | 四时序库在统一 **TSBS 场景矩阵**下的读写对比（非 HA） |
| **库** | **IoTDB · KaiwuDB · InfluxDB · TDengine**（4） |
| **场景来源** | 飞书 TSBS 四场景 + 现有 `generated/compare/tsbs-scenarios/` |
| **对照** | 现有 `run-tsbs-scenarios.sh` / B1 write-1h；A7 = **正式 suite 编号**，纳入 A 矩阵叙事 |

### 场景表（建议与现网一致）

| 场景 | scale | 时间窗 | 模式 |
|------|-------|--------|------|
| 1 | 100 | 31 天 | write + read 各一档 |
| 2 | 4,000 | 4 天 | write + read |
| 3 | 100,000 | 3 小时 | write + read（可先缩小 scale 冒烟） |
| 4 | 1,000,000 | 3 分钟 | write + read（burst；慎全量） |

首轮正式：**场景 1–2 全量 + 场景 3 缩小冒烟**；场景 4 可选或降 scale。

### 参数建议

- `useCase: cpu-only`（正式 A7）；重工写入另用 `python3 scripts/lab/generate_tsbs_scenarios.py --use-case shig`（`runQueries` 强制 false）
- `workers` 与 scenarios README 对齐（当前生成器约 10）
- `runQueries: false`（write）/ `true`（read；仅 cpu-only）
- `chaos.enabled: false`
- 写路径：`snapshot` + 对账（`accountingHa` / TSBS 自动 insert-HA）建议 **默认开**，便于与 A8 口径衔接
- cgroup：`medium-8c32g`（与 A2/A5 同档）。`run-a-suite.sh` 在 `HAB_CGROUP_PROFILE` 未设置时写入该档，覆盖 A7 与 a7s34

### 产物（已落地）

```text
generated/compare/tsbs-scenarios/   # generate_tsbs_scenarios.py 再生
scripts/lab/run-a7.sh               # → run-a-suite.sh --suite a7（场景 1–2 × 4 库 × R/W）
generated/compare/tsbs-write/       # P1 B1 含 IoTDB write-1h
```

### 验收

- 4 库 × 约定场景 × write（及约定 read）**COMPLETED** + `report.md`
- 产出 `compare-a-a7-*`；读写指标可横向对比
- 对账开启时：写档 verify **PASSED**（或文档标明某库 COUNT 方言限制）

### 墙钟（粗估，串行）

场景 1–2 × 4 库 × (write+read) ≈ **数小时～1 天**（视数据生成与集群负载）；含场景 3 全量则显著变长。

---

## A8 — 高可用一致性测试（1h）

### 定位

| 项 | 定义 |
|----|------|
| **目标** | 分布式库在 **节点故障** 下测 **业务 RTO + 插入对账 RPO**（1h 窗） |
| **时长** | 单库稳态约 **1h**（含 ≥1–2 轮 inject/recover，`cycleIntervalSec` 与现网 HA 档对齐） |
| **HA** | **仅分布式**（`ha: true`）；单机库不进正式 A8 |
| **对账** | **必须**：`verify.accountingHa`（或驱动自动 accounting）+ `snapshot.tables`；推荐 `rpoWindow: per-fault` |

### 库范围（分布式，含用户点名）

按 `db-capabilities.yaml` 当前登记，A8 **候选全集**：

| 库 | 模型 | 故障脚本现状 | 备注 |
|----|------|--------------|------|
| **IoTDB** | 时序 | **待补** inject/recover | 用户明确要求 |
| **TDengine** | 时序 | 已有 ha-node / B2 | 行级 RPO 可能弱，报告需标注 |
| **KaiwuDB** | 双栈 | 已有 | TSBS 或 sysbench/TPC-C HA 择一主场景 |
| **OceanBase** | 关系 | 已有 | 用户明确要求 |
| **TiDB** | 关系 | 已有 | |
| **CockroachDB** | 关系 | 已有 | |
| **Yugabyte** | 关系 | 已有 | |

**不进 A8：** PostgreSQL / MySQL / InfluxDB / openGauss（`ha: false` / standalone）。

首轮建议最小集（与「包括 iotdb、td、oceanbase 等」对齐）：

1. IoTDB（TSBS HA）  
2. TDengine（TSBS HA）  
3. OceanBase（sysbench insert-only 或 TPC-C accountingHa）  
4. KaiwuDB（TSBS 或关系 HA 二选一，避免双场景重复）  
5. TiDB / CRDB / YB（关系 HA，与 OB 同 workload 族）

### 工作负载建议

| 库类型 | 驱动 | 说明 |
|--------|------|------|
| 时序（IoTDB / TD / KW-ts） | `tsbs` 写 + HA | 对齐现有 `tsbs-*-ha-2h`，压成 **1h** 档 |
| 关系（OB / TiDB / CRDB / YB / KW-rel） | `sysbench` **insert-only**（或 TPC-C + `accountingHa`） | 对账路径成熟；与「一致性」目标一致 |

故障类型首轮：**`node-process`（杀进程 + recover）**；网络/磁盘/断电后续扩展。

### 验收

单库 PASSED：

1. COMPLETED + `report.md`  
2. 至少一轮故障：**RTO 可计算**（或明确 no-dip）  
3. **对账 PASSED**：`post ≈ baseline + accounted`（容差 `maxRowDelta`）；per-fault 取 worst missing  
4. 失败须可归因（脚本未恢复 / COUNT 方言 / 租户 OOM 等）

### 墙钟

7 库 × ~1.5–2.5h（含装数/恢复）串行 ≈ **1–2 天**。

---

## A9 — 长时间稳定性 + 高可用（8h）

### 定位

| 项 | 定义 |
|----|------|
| **目标** | **长稳 + 周期性 HA**：8h 窗口内持续负载，并穿插故障，同时保留对账 |
| **时长** | 单库 **`steadySec: 28800`（8h）** |
| **库** | **A7 ∪ A8 全库**（见下表） |
| **对照** | A6 = 关系 7 库 **无 HA** 8h；A9 = 扩及时序 + **带 HA/对账** |

### 「这里的所有数据库」清单

| 库 | 进 A9 | 8h 形态 |
|----|-------|---------|
| IoTDB | ✓ | TSBS 写稳 + 周期 HA + 对账 |
| KaiwuDB | ✓ | 双栈选主场景（建议 TSBS HA 或 sysbench HA 固定一种） |
| InfluxDB | ✓ | **仅长稳、无正式 HA**（standalone）；对账仍建议开 |
| TDengine | ✓ | TSBS + HA + 对账 |
| OceanBase | ✓ | sysbench/TPC-C + HA + 对账 |
| TiDB | ✓ | 同左 |
| CockroachDB | ✓ | 同左 |
| Yugabyte | ✓ | 同左 |

**不强制进 A9：** 纯单机关系 PG/MySQL（已由 A6 覆盖无 HA 长稳）；若产品要求「全实验室库」可另加 A9-standalone 附录，不进正式 HA 对比。

### 参数建议

- 关系：对齐 A6 mix（或 insert-only 若优先对账纯度），`threads` 首轮 **32–64**（OB 慎 64）
- 时序：workers 低于 B1 峰值档，避免 8h + kill 双杀集群
- `cycleIntervalSec`：使 8h 内 **≥3–4 轮** 故障（例如 90–120 min）
- `hostSampleIntervalSec: 30`（同 A6）
- `verify` + `rpoWindow: per-fault` **默认开**
- cgroup：关系大库 `large-16c64g`；时序 `medium-8c32g`（可按库覆盖）

### 验收

在 A6 稳定性判据之上增加：

- 多轮故障后库仍可恢复；worst RTO / worst RPO 写入报告  
- 对账：全窗或 per-fault **不因静默丢行而假 PASSED**  
- Influx：只验收长稳 + 对账，报告标注 **无 HA**

### 墙钟

8 库 × ~8–10h ≈ **3–4+ 天**串行；必须 `CONTINUE_ON_ERROR=1` + `--resume`，与 A6 错峰。

---

## 与既有资产对照

| 已有 | 与 A7–A9 |
|------|----------|
| `tsbs-scenarios/` + `run-tsbs-scenarios.sh` | A7 直接升级为正式 suite |
| `tsbs-write` B1、`tsbs-ha` B2 | A7/A8 的时长与库表子集；IoTDB 需补齐 |
| A5/A6 sysbench 7 库 | A8/A9 关系侧 workload 模板 |
| Sysbench/TPC-C HA fixtures + `accountingHa` | A8/A9 对账实现路径 |
| `ha-node/*` | 缺 **iotdb-***；TD/OB 等已有 |
| A1–A6 / `run-a-suite.sh` | 落地时注册 `a7`/`a8`/`a9` |

---

## 落地任务（尚未开工）

### A7

1. ~~确认正式场景集合（1–2 必做）~~  
2. ~~`run-a-suite.sh` 注册 `a7`；`run-a7.sh`；YAML 生成器修缩进 + IoTDB `sql_dialect=table`~~  
3. lab 上确认 Influx `:8181` / IoTDB `:6667` 可用后正式批跑  
4. dry-run → 场景 1 冒烟 → `./scripts/lab/run-a7.sh` + compare  

### A8

1. 补 **IoTDB** `ha-node` inject/recover + 安装 bundle  
2. 生成 `*-ha-consistency-1h.yaml`（时序 TSBS / 关系 insert-only 或 TPC-C）  
3. 默认 `snapshot` + `accountingHa` + `rpoWindow: per-fault`；修 TD/IoTDB COUNT 方言  
4. 注册 `a8`；杀进程冒烟 → 1h 全分布式串行  

### A9

1. 从 A8 YAML 拉长 `steadySec=28800`，加密故障轮次  
2. Influx 单独「稳-only」profile  
3. 注册 `a9`；与 A6/A8 资源与 resume 策略写清  
4. 分批开跑（建议先 IoTDB+TD+OB，再补齐）  

---

## 决策已拍板（本次）

| 项 | 结论 |
|----|------|
| A7 库 | 固定 4：IoTDB、KaiwuDB、InfluxDB、TDengine |
| A8 | 1h HA + **对账**；库 = 分布式（含 IoTDB、TD、OceanBase 等） |
| A9 | 8h 稳+HA；库 = **A7∪A8**；Influx 无正式 HA |
| 对账 | 时序 + 关系均支持插入会计对账（非 Jepsen） |
| 实施时机 | **先不开发**；A6/P1 与 75 长跑完成后按本文落地 |

待实施前可再定：A8 关系侧默认 **sysbench insert-only** 还是 **TPC-C accountingHa**；A9 KaiwuDB 固定 TSBS 还是关系 HA。
