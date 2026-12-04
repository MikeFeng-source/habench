# 数据库测评前置检查（Bench Preflight）

对齐单次正式测试流程（`docs/single-run-automation-flow.excalidraw`）步骤 **1 / 4**。  
**不含** 2a 进程重装 / 清空重建本身（那是单独运维动作）。

## 脚本

```bash
# 推荐：基础 7 库连通/进程/集群 + 测评门禁
./scripts/lab/check-bench-preflight.sh --base

./scripts/lab/check-bench-preflight.sh --base --profile medium-8c32g
./scripts/lab/check-bench-preflight.sh --base --profile large-16c64g --strict-cgroup   # A4
./scripts/lab/check-bench-preflight.sh --db oceanbase,cockroachdb --min-disk-gb 100
```


| 退出 | 含义 |
|------|------|
| `0` | 无 `FAIL`（可有 `WARN`） |
| `1` | 存在 `FAIL` → **禁止进入 Ax** |

须在**宿主机网络**执行（非 Cursor sandbox）。

## 检查项 ↔ 流程需求

| 类别 | 检查 | 失败策略 |
|------|------|----------|
| 连通/进程/集群 | `--base` → `check-7db-lab --process --cluster` | FAIL |
| SSH 采集通道 | 三节点 `:2233` + `/tmp` 可写探针 | FAIL |
| 磁盘余量 | `/data/fyx/ssd` avail ≥ `MIN_DISK_GB`（默认 80） | FAIL |
| data_paths | 各库 hint 路径存在且可 `du`（L2 目录增长） | FAIL if missing |
| cgroup | leaf 存在；`procs>0`；可选 profile | 默认 WARN；`--strict-cgroup` → FAIL |
| 版本 | SQL `version()` 可读 | WARN if empty |
| 连接数 | `max_connections` ≥ `SUT_THREADS_HINT`（默认 80） | FAIL if below |
| OB 内存 | 尽力读 `memory_limit` | WARN |
| CRDB license | 尽力读 enterprise.license | WARN if unset |
| 驱动 JVM | 本机 Java 17 优先 | WARN |

## 仍不在本检查内（须另做）

- 2a 停库→清数据→init（见 `docs/lab-db-ops-runbook.md`）
- 2b `inspectLoad` PK/索引硬检（装数路径）
- 3 参数 apply/读回快照
- 7 L2 报告门禁（跑后 `check-upload`）
- cgroup **硬匹配** profile：用 `run-a-matrix-all.sh --verify-cgroup --suite aN`

## 接入正式跑批

```bash
# 单套件 + 门禁（推荐）
./scripts/lab/run-a-suite.sh --suite a2 --preflight --require-report-gate --require-complete

# 矩阵正式路径（锁 + 预检 + L2-lite + 齐套 + cgroup 回滚）
./scripts/lab/run-a-matrix-all.sh --suite a2 --formal

# 端到端封装（同上 --formal）
./scripts/lab/run-bench-flow.sh --suite a2
```

| 开关 | 作用 |
|------|------|
| `--preflight` | 开跑前执行本脚本 `--base` |
| `--require-report-gate` | 无 `tps_series` / 严模式下缺 host·datadir → 不计 OK |
| `--require-complete` | 声明库未全 OK → 跳过 compare，标 PARTIAL |
| `--formal`（matrix） | 上述门禁 + lab lock + cgroup rollback |

## Agent skill

`habench-lab-db-health`：测评 / preflight 场景优先跑本脚本（建议带 `--base`）。
