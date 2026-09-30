# TSBS 写吞吐正式对比（时序库）

**硬约束：** TSBS 正式对比**仅含时序数据库产品**（见 `config/db-capabilities.yaml` → `tsbs_formal: true`）。

统一：`workers=8`、`runQueries: false`（写为主）、`ha=false`、`collectHw/collectHostMetrics: true`。

## 正式套件（矩阵 B1 / P1）

| 文件 | 产品 | 时长 | target |
|------|------|------|--------|
| `tsbs-kaiwudb-write-10m.yaml` | KaiwuDB | 10m | kaiwudb2.0 |
| `tsbs-tdengine-write-10m.yaml` | TDengine | 10m | TDengine |
| `tsbs-iotdb-write-10m.yaml` | IoTDB | 10m | iotdb |
| **`tsbs-kaiwudb-write-1h.yaml`** | KaiwuDB | **1h（B1）** | kaiwudb2.0 |
| **`tsbs-tdengine-write-1h.yaml`** | TDengine | **1h（B1）** | TDengine |
| **`tsbs-iotdb-write-1h.yaml`** | IoTDB | **1h（B1）** | iotdb |

**四场景读写（矩阵 A7）：** 见 [`../tsbs-scenarios/README.md`](../tsbs-scenarios/README.md)  
支持 KaiwuDB / TDengine / IoTDB / InfluxDB。

B1 相位：warmup 120s + steady 3450s + post 30s；时间窗 `2016-01-01`→`2016-01-02`（24h 模拟数据）。

TDengine JDBC：实验室 `taosadapter` 端口 **6042**。  
IoTDB JDBC：**2.x** + URL `?sql_dialect=table`（表模型；默认 tree 会拒 `USE`/`CREATE TABLE`）。

**不在 B1 写吞吐正式矩阵：**

- PostgreSQL / CockroachDB / Yugabyte / openGauss（纯关系；冒烟用 `--allow-impl-tsbs`）
- InfluxDB：进 A7 场景矩阵，不进 B1 三库写对比

## 批跑（B1）

```bash
./scripts/lab/run-tsbs-write-1h.sh
./scripts/lab/run-tsbs-write-1h.sh --dry-run
./scripts/lab/run-tsbs-write-1h.sh --db iotdb
./scripts/lab/run-tsbs-write-1h.sh --compare-only
```

或单库：

```bash
cd target/run
./runExperiment.sh ../../generated/compare/tsbs-write/tsbs-kaiwudb-write-1h.yaml
./runExperiment.sh ../../generated/compare/tsbs-write/tsbs-tdengine-write-1h.yaml
./runExperiment.sh ../../generated/compare/tsbs-write/tsbs-iotdb-write-1h.yaml
```

HA 套件见 [`../tsbs-ha/README.md`](../tsbs-ha/README.md)（矩阵 B2）。A7 场景见 `scripts/lab/run-a7.sh`。
