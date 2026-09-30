# A6 测试计划：7 库 · Sysbench 增删改查混合 · 8h 稳定性

## 1. 定位

| 项 | 定义 |
|----|------|
| **Suite** | **A6**（接在 A1–A5 正式矩阵之后） |
| **目标** | 长时间稳定性：持续混合读写下不崩溃、吞吐不坍塌、错误可控 |
| **场景** | Sysbench OLTP **增删改查混合**（非 HA、不注入故障） |
| **范围** | **7 库**：PostgreSQL / MySQL / TiDB / KaiwuDB / OceanBase / CockroachDB / Yugabyte |
| **单库时长** | **稳态 8h**（`steadySec: 28800`） |
| **对照** | A5 = 同场景短时压力（64 线程 · 1h）；A6 = 同 mix 族、加长到 8h 稳定性 |

与 A5 关系：workload 形态对齐，时长与验收从「峰值吞吐」转为「长稳」。

## 2. 工作负载（建议默认）

沿用 A5 / 正式 stress 的 **平衡混合**（权重和 = 100）：

| 操作 | 权重 | 含义 |
|------|------|------|
| pointSelect | 10 | 点查 |
| simpleRange / sum / order / distinct | 15+5+5+5 | 范围读 |
| indexUpdate / nonIndexUpdate | 15+15 | 改 |
| delete | 15 | 删 |
| insert | 15 | 增 |

即：**读约 40% · 改 30% · 删 15% · 增 15%**（增删改查均覆盖）。

可选对比档（若需更偏「写稳」）：

| 档 | mix 概要 | 用途 |
|----|----------|------|
| **A6-balanced**（默认） | 如上 A5 同款 | 主报告 |
| A6-rw70 | 读 70 / 写 30（insert+update+delete） | 偏读业务 |
| A6-crud25 | 点查/插/改/删 各 25（range=0） | 纯 CRUD 四等分 |

首轮只落地 **A6-balanced**，避免矩阵爆炸。

## 3. 压测参数（建议）

| 参数 | 建议值 | 说明 |
|------|--------|------|
| `threads` | **64**（与 A5 对齐） | 稳定性对比 A5 更直接；OB/内存紧张库可单库降到 32 |
| `tables` | 4 | 与 A5 一致 |
| `tableSize` | 10000 | 与 A5 一致；磁盘紧可维持，后续可开 `100000` 大表档 |
| `recreateSchema` | true | 每库开跑前重建，避免脏数据 |
| `governor` | **false** | 不限速（与 A5 stress 一致）；若要「稳态限速长跑」另开 A6-steady 档 |
| `chaos` | false | 无故障注入 |
| `report.collectHw` / `collectHostMetrics` | true | 长跑必需：CPU/mem/disk + host 时序 |
| `hostSampleIntervalSec` | **30**（8h 建议） | 比 1h 档略疏，控制指标体积 |

### 相位（单库）

```text
warmingUpSec:     300      # 5 min
steadySec:      28800      # 8 h  ← 稳定性窗口
postSteadySec:     60
recovery*:       默认即可（无故障）
```

单库墙钟 ≈ **8h + 装数 + 报告**（装数通常数分钟级；大表或慢库另计）。

## 4. 产物命名与目录

```text
generated/compare/sysbench-stress/
  sysbench-<db>-stress-64-8h.yaml     # A6 正式 profile × 7

scripts/lab/
  run-a6.sh                           # → run-a-suite.sh --suite a6
  run-a-suite.sh                      # load_jobs 增加 a6
  run-a-matrix-all.sh                 # ALL_SUITES 含 a6；cgroup medium-8c32g
```

实验名：`sysbench-<db>-stress-64-8h`  
报告：`generated/reports/sysbench-*-stress-64-8h-<ts>/`  
汇总：`generated/reports/compare-a-a6-<ts>/`

## 5. 执行方式

### 5.1 串行（推荐，实验室默认）

```bash
# 干跑
./scripts/lab/run-a-suite.sh --suite a6 --dry-run

# 正式（单库失败继续）
CONTINUE_ON_ERROR=1 ./scripts/lab/run-a-suite.sh --suite a6

# 或挂后台
nohup ./scripts/lab/run-a-suite.sh --suite a6 \
  > generated/batch/a6-nohup.log 2>&1 &
```

库顺序（与 A5 一致，便于对照）：

1. PostgreSQL → 2. MySQL → 3. TiDB → 4. KaiwuDB → 5. OceanBase → 6. CockroachDB → 7. Yugabyte

### 5.2 墙钟估算

| 项 | 量级 |
|----|------|
| 单库 | ~8.2–9h（含 warm + 报告） |
| 7 库串行 | **~2.5–3.5 天** |
| 建议开跑窗口 | 工作日傍晚启动 / 周末整段 |

### 5.3 资源提示（DB 节点）

与 A5 同档：`HAB_CGROUP_PROFILE=medium-8c32g`  
OceanBase：A4 暴露过 **租户内存 2GB + 高并发** 问题；A6 开跑前确认单元内存 ≥ 8–16GB，或该库 `threads: 32`。

## 6. 验收标准（稳定性）

单库 **PASSED** 需同时满足：

1. 实验相位 **COMPLETED**（非 FAILED / 进程崩溃）
2. 产出 `report.md` + `report.html` + TPS 图
3. STEADY 窗口内：
   - **无长时间零吞吐**（例如连续 ≥10 min TPS≈0）
   - 错误率：事务错误占比 **&lt; 1%**（或按库单独放宽 CRDB/YB）
   - 吞吐：相对 STEADY 前 1h 均值，后段（末 1h）跌幅 **&lt; 30%**（排除已知维护窗口）
4. 主机：无 OOM kill；磁盘未满；DB 进程存活

套件级：

- 7/7 PASSED → A6 正式通过  
- ≥5/7 PASSED 且失败库有归因 → 可出「有条件通过」compare，失败库补跑  

## 7. 前置检查（开跑清单）

- [ ] 75/76/77：7 库 TCP/SQL 健康（`check-7db-lab.sh`）
- [ ] 磁盘：各库 data 目录剩余 ≥ 预估增长的 2×（8h 写放大）
- [ ] OceanBase：租户/unit 内存与 `ob_query_timeout` 已按长 DDL/大事务调过（本场景以 DML 为主，仍建议内存充足）
- [ ] UI `:8080` 可用；`habench.jar` 为含 DDL timeout 修复的版本
- [ ] A5 若仍在跑：等 A5 结束后再启 A6（同机串行）

## 8. 风险与对策

| 风险 | 对策 |
|------|------|
| 墙钟过长 | `--from` / 单库 YAML 补跑；`CONTINUE_ON_ERROR=1` |
| OB 内存不足 | 降 threads=32；升 unit 内存 |
| 指标文件过大 | `hostSampleIntervalSec=30`；报告裁剪 STEADY 窗 |
| 中途掉电/杀进程 | 按库补跑；不要整 suite 从头（compare-only 汇总已有报告） |
| 与 A4/A5 资源争用 | A6 单独时段；禁止并行第二套 stress |

## 9. 落地任务（实施顺序）

1. **生成 7 份** `sysbench-*-stress-64-8h.yaml`（从 `*-64-1h.yaml` 改 `steadySec/warmingUpSec/name`）  
2. **`run-a-suite.sh` / `run-a6.sh` / `run-a-matrix-all.sh`** 注册 a6  
3. dry-run + 单库 **10–30 min 冒烟**（可临时改短 `steadySec`）  
4. 全量 7×8h 串行  
5. 出 `compare-a-a6-*` 与稳定性结论表  

## 10. 与现有矩阵对照

| Suite | 场景 | 时长 | 库数 | 目的 |
|-------|------|------|------|------|
| A5 | sysbench 混合 stress | 1h | 7 | 短时压力 |
| **A6** | **sysbench 混合 stress** | **8h** | **7** | **长稳（无 HA）** |
| is80s20-*-2h | insert80/select20 | 2h | 7 | 写倾斜对照（非 A6） |
| A7–A9 | 时序场景 / HA 对账 1h / 稳+HA 8h | 见计划 | 时序 4 + 分布式等 | **后续**：[`A7-A9-PLAN.md`](A7-A9-PLAN.md) |

---

**决策确认点（实施前可再定）：**

1. threads 默认 **64** 还是稳妥 **32**？  
2. 是否坚持 **不限速**（与 A5 一致），还是稳定性要 **governor 限速**？  
3. 是否接受串行 **~3 天** 墙钟，还是要拆成两批并行（一般不建议同集群）？
