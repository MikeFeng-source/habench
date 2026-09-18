# Sysbench 跨库极限对比（stress / unlimited）

统一参数：`targetTps=0`（governor 关闭）、`ha=false`、默认 mixed OLTP、`recreateSchema=true`。

MySQL 系 JDBC 已加 `cachePrepStmts=true&prepStmtCacheSize=256`（与 `useServerPrepStmts` 配套）。


| 套件 | 并发 | 时长 | 用途 |
|------|------|------|------|
| `*-stress-32-10m.yaml` | 32 | 10m | 冒烟 / 调参 |
| `*-stress-32-30m.yaml` | 32 | 30m | 中等对照 |
| `*-stress-32-1h.yaml` | 32 | 1h | 正式极限（32 并发） |
| `*-stress-64-1h.yaml` | **64** | **1h** | 正式极限（64 并发） |
| `*-stress-128-30m.yaml` | **128** | **30m** | 128 并发中等时长 + 硬件/主机资源采集 |
| `*-stress-128-2h.yaml` | **128** | **2h** | 正式极限（128 并发）+ 硬件/主机资源采集 |

## 一键跑批 + 对比报告

```bash
# 64 并发 / 1h：顺序跑 7 库，结束后自动 generate_compare_report
./scripts/lab/run-7db-sysbench-stress-64-1h.sh

# 定时开跑（例如今晚 19:00）
./scripts/lab/run-7db-sysbench-stress-64-1h.sh --schedule 19:00

# 仅用已有单库报告重新汇总（不发压）
./scripts/lab/run-7db-sysbench-stress-64-1h.sh --compare-only

# 32 并发同理
./scripts/lab/run-7db-sysbench-stress-1h.sh --compare-only
```


## 一键跑批 + 对比报告（128 并发 / 30m + 硬件指标）

```bash
# 顺序跑 7 库（约 3.5h+），YAML 已开 collectHw + collectHostMetrics（SSH :2233）
./scripts/lab/run-7db-sysbench-stress-128-30m.sh

./scripts/lab/run-7db-sysbench-stress-128-30m.sh --schedule 19:00
./scripts/lab/run-7db-sysbench-stress-128-30m.sh --compare-only
./scripts/lab/run-7db-sysbench-stress-128-30m.sh --dry-run
```

## 一键跑批 + 对比报告（128 并发 / 2h + 硬件指标）

```bash
# 顺序跑 7 库（约 14h+），YAML 已开 collectHw + collectHostMetrics（SSH :2233）
./scripts/lab/run-7db-sysbench-stress-128-2h.sh

./scripts/lab/run-7db-sysbench-stress-128-2h.sh --schedule 19:00
./scripts/lab/run-7db-sysbench-stress-128-2h.sh --compare-only
./scripts/lab/run-7db-sysbench-stress-128-2h.sh --dry-run
```

前置：`mvn -DskipTests package`；**先起 Console UI**（`./target/run/runUIServer.sh`，跑批脚本默认会尝试拉起）以便发压端 SQL 指标入库；本机对 DB 节点 `root@host:2233` 免密 SSH；远端有 `scripts/ha-node/host_metrics_collector.sh`（实验开始会自动 scp）。

## 7 套环境（128 并发 / 30m）

| 库 | YAML | 端点 |
|----|------|------|
| PostgreSQL | `sysbench-postgresql-stress-128-30m.yaml` | `10.110.105.75:5432` |
| MySQL | `sysbench-mysql-stress-128-30m.yaml` | `10.110.105.75:3306` |
| TiDB | `sysbench-tidb-stress-128-30m.yaml` | `75/76/77:4000` |
| KaiwuDB | `sysbench-kaiwudb-stress-128-30m.yaml` | `75:26267,76:26268,77:26269` |
| OceanBase | `sysbench-oceanbase-stress-128-30m.yaml` | `75/76/77:2881` |
| CockroachDB | `sysbench-cockroachdb-stress-128-30m.yaml` | `75:26367,76:26368,77:26369` |
| Yugabyte | `sysbench-yugabyte-stress-128-30m.yaml` | `75/76/77:5433` |

相位：warmup 120s + steady 1650s + post 30s ≈ 30m。报告含节点硬件快照 + 主机 CPU/内存/磁盘 IO 时序（`host_metrics/`）。

## 7 套环境（128 并发 / 2h）

| 库 | YAML | 端点 |
|----|------|------|
| PostgreSQL | `sysbench-postgresql-stress-128-2h.yaml` | `10.110.105.75:5432` |
| MySQL | `sysbench-mysql-stress-128-2h.yaml` | `10.110.105.75:3306` |
| TiDB | `sysbench-tidb-stress-128-2h.yaml` | `75/76/77:4000` |
| KaiwuDB | `sysbench-kaiwudb-stress-128-2h.yaml` | `75:26267,76:26268,77:26269` |
| OceanBase | `sysbench-oceanbase-stress-128-2h.yaml` | `75/76/77:2881` |
| CockroachDB | `sysbench-cockroachdb-stress-128-2h.yaml` | `75:26367,76:26368,77:26369` |
| Yugabyte | `sysbench-yugabyte-stress-128-2h.yaml` | `75/76/77:5433` |

相位：warmup 120s + steady 7050s + post 30s ≈ 2h。报告含节点硬件快照 + 主机 CPU/内存/磁盘 IO 时序（`host_metrics/`）。

## 7 套环境（64 并发 / 1h）

| 库 | YAML | 端点 |
|----|------|------|
| PostgreSQL | `sysbench-postgresql-stress-64-1h.yaml` | `10.110.105.75:5432` |
| MySQL | `sysbench-mysql-stress-64-1h.yaml` | `10.110.105.75:3306` |
| TiDB | `sysbench-tidb-stress-64-1h.yaml` | `75/76/77:4000` |
| KaiwuDB | `sysbench-kaiwudb-stress-64-1h.yaml` | `75:26267,76:26268,77:26269` |
| OceanBase | `sysbench-oceanbase-stress-64-1h.yaml` | `75/76/77:2881` |
| CockroachDB | `sysbench-cockroachdb-stress-64-1h.yaml` | `75:26367,76:26368,77:26369` |
| Yugabyte | `sysbench-yugabyte-stress-64-1h.yaml` | `75/76/77:5433` |

相位：warmup 120s + steady 3450s + post 30s ≈ 1h。

端点来自本实验室既有配置（可按环境改 YAML 中 JDBC URL）。
