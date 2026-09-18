# TSBS 写吞吐正式对比（时序库）

**硬约束：** TSBS 正式对比**仅含时序数据库产品**（见 `config/db-capabilities.yaml` → `tsbs_formal: true`）。

统一：`workers=8`、`runQueries: false`（写为主）、`ha=false`、`collectHw/collectHostMetrics: true`。

## 正式套件

| 文件 | 产品 | 时长 | target |
|------|------|------|--------|
| `tsbs-kaiwudb-write-10m.yaml` | KaiwuDB | 10m | kaiwudb2.0 |
| `tsbs-tdengine-write-10m.yaml` | TDengine | 10m | TDengine |
| **`tsbs-kaiwudb-write-1h.yaml`** | KaiwuDB | **1h（矩阵 B1）** | kaiwudb2.0 |
| **`tsbs-tdengine-write-1h.yaml`** | TDengine | **1h（矩阵 B1）** | TDengine |

**四场景套件（飞书 TSBS runbook）：** 见 [`../tsbs-scenarios/README.md`](../tsbs-scenarios/README.md)  
支持 KaiwuDB / TDengine / **IoTDB** / **InfluxDB**，各含 write + read YAML。

B1 相位：warmup 120s + steady 3450s + post 30s；时间窗 `2016-01-01`→`2016-01-02`（24h 模拟数据，避免发压窗口内数据耗尽）。

TDengine JDBC：实验室 `taosadapter` 端口 **6042**（1h 套件已对齐；旧 10m 若仍写 6041，请按现网改）。

**不在正式矩阵：**

- PostgreSQL / CockroachDB / Yugabyte / openGauss（纯关系；若需实现冒烟：`--allow-impl-tsbs`）
- InfluxDB / IoTDB：见 `tsbs-scenarios/`（`tsbs_impl: true`，SQL 写入）

## 批跑（B1）

```bash
./scripts/lab/run-tsbs-write-1h.sh
./scripts/lab/run-tsbs-write-1h.sh --dry-run
./scripts/lab/run-tsbs-write-1h.sh --compare-only
```

或单库：

```bash
cd target/run
./runExperiment.sh ../../generated/compare/tsbs-write/tsbs-kaiwudb-write-1h.yaml
./runExperiment.sh ../../generated/compare/tsbs-write/tsbs-tdengine-write-1h.yaml
```

跑完后用 `generate_compare_report.py` 聚合（仅上表正式条目）。

HA 套件见 [`../tsbs-ha/README.md`](../tsbs-ha/README.md)（矩阵 B2）。
