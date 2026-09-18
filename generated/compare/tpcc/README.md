# TPC-C 跨库对照 + 1000 仓无限流

**tpmC ≡ NOPM**（New-Order 事务数 / 分钟）。Console 与报告均按此展示；`bmsql.driver.tpm` 是**全部事务类型**/分钟，不是 tpmC。

## 数据库支持矩阵

| 库 | TPCC 可跑 | 方言 `db=` | JDBC | 对照 YAML (10/50) | wh1000 无限流 | 备注 |
|----|:---------:|------------|------|:-----------------:|:-------------:|------|
| **kaiwudb** | ✓ | `postgres` | PG | ✓ | ✓ | 一线；HA smoke 有 |
| **postgresql** | ✓ | `postgres` | PG | ✓ | ✓ | 一线 |
| **mysql** | ✓ | `mysql` | MySQL | ✓ | ✓ | 一线 |
| **tidb** | ✓ | `tidb` / `mysql` | MySQL | ✓ | ✓ | 一线；HA smoke 有 |
| **oceanbase** | ✓ | `mysql` | MySQL | ✓ | ✓ | 一线；用户常 `root@sys` |
| **cockroachdb** | 实验 | `postgres` | PG-wire | — | 模板见下 | 无独立 fixture；先冒烟 |
| **yugabyte** | 实验 | `postgres` | PG-wire | — | 模板见下 | 生成器有预设；无对照产物 |

方言枚举只有 `oracle|postgres|mysql|tidb|mariadb|…`；kaiwudb / oceanbase / CRDB / YB 复用 PG 或 MySQL 分支。

---

## 小仓对照（10 / 50 WH，压力测试 / 无限流）

| 文件 | 仓数 | 库 |
|------|------|-----|
| `tpcc-<db>-wh10-10m.yaml` | 10 | kaiwudb / postgresql / mysql / tidb / oceanbase |
| `tpcc-<db>-wh50-10m.yaml` | 50 | 同上 |

配套 props：`props.<db>.wh10` / `props.<db>.wh50`。

**压力测试**（测极限）：

- YAML：`governor.enabled: false`（无 12.86）
- props：用 `props.<db>.wh*.stress`（`thinkTimeMultiplier=0` + `keyingTimeMultiplier=0`）

仅关 governor 不够：官方 `think/keying=1.0` 仍会把吞吐卡在约 **12.86 tpmC/W** 附近。

公平使用稳态：原 `props.<db>.wh*`（think/keying=1.0）+ `nopmLimitPerWarehouse: 12.86`。

```bash
cd target/run
./runExperiment.sh ../../generated/compare/tpcc/tpcc-kaiwudb-wh10-10m.yaml
```

---

## 中仓 1h 正式套件（矩阵 A3 / A4）

| 矩阵 | 仓数 | 时长 | 库 | YAML |
|------|------|------|-----|------|
| **A3** | 50 | 1h | PostgreSQL / MySQL / TiDB | `tpcc-*-wh50-stress-1h.yaml` |
| **A3** | 100 | 1h | PostgreSQL / MySQL / TiDB | `tpcc-*-wh100-stress-1h.yaml` |
| **A4** | 100 | 1h | PostgreSQL / TiDB / OceanBase | 同上 + `tpcc-oceanbase-wh100-stress-1h.yaml` |

配套 props：`props.<db>.wh50.stress` / `props.<db>.wh100.stress`（think/keying=0，`loadWorkers` 16/24，`sutThreads=80`）。

报告默认：`collectHw: true` + `collectHostMetrics: true`。

规格提示（可选，DB 机）：

```bash
export HAB_CGROUP_PROFILE=medium-8c32g   # A3
export HAB_CGROUP_PROFILE=large-16c64g   # A4
# 或：db-start.sh <db> --cpu 16 --memory 64G -- …
```

批跑：

```bash
./scripts/lab/run-tpcc-stress-1h-suite.sh --suite a3-wh50
./scripts/lab/run-tpcc-stress-1h-suite.sh --suite a3-wh100
./scripts/lab/run-tpcc-stress-1h-suite.sh --suite a4-wh100
./scripts/lab/run-tpcc-stress-1h-suite.sh --suite a3-wh50 --dry-run
```

装数注意：wh100 首次 `prepareSchema: true` 耗时另计；磁盘与连接数按 wh 放大预留。

---

## 1000 仓无限流（stress）

配置：

| 文件 | 说明 |
|------|------|
| `props.<db>.wh1000` | `warehouses=1000`，`loadWorkers=32`，`sutThreads=80` |
| `tpcc-<db>-wh1000-unlimited-10m.yaml` | `governor.enabled: false`（真无限流） |

已覆盖：kaiwudb / postgresql / mysql / tidb / oceanbase。

CRDB / Yugabyte：复制同结构 props，改 `conn`/`user`/`password`，`db=postgres`；或：

```bash
python3 .cursor/skills/habenchmark-generate-config/scripts/generate_experiment.py \
  --db cockroachdb --scene tpcc --target-tps 0 \
  --endpoints 'host:port' --duration 10m \
  -o generated/compare/tpcc/tpcc-cockroachdb-wh1000-unlimited-10m.yaml
# 再把 propertiesFile 指到 warehouses=1000 的 props
```

### 装数前 checklist

- [ ] 磁盘 ≥ **200–300 GB**（含副本放大）
- [ ] 发压端 JVM ≥ **8–16g**
- [ ] DB `max_connections` ≥ `sutThreads` + 余量（示例 80）
- [ ] 装数与 HA 周期不要叠加

### 装数 / 发压

1. 首次：`prepareSchema: true` 只装一次  
2. 之后：`prepareSchema: false` 复用  
3. 无限流：YAML 中 **`governor.enabled: false`**（不要只靠注释里的 rate=unlimited）  
4. 可选：`useWarehouseFrom` / `useWarehouseTo` 切片跑仓，数据仍是 1000 仓  

公平限速（非本目录默认）：`governor.enabled: true` + `nopmLimitPerWarehouse: 12.86` → 全量约 **12860 tpmC**。

生成器：

| 意图 | 参数 |
|------|------|
| 无限流 | `--scene tpcc --target-tps 0`（默认）→ `governor.enabled: false` |
| 公平 tpmC | `--nopm-limit 12.86` |

---

## 报告与 tpmC

单库报告（`generate_ha_report.py`）在 TPC-C 下会写：

- 平均 / 峰值 / 最低 **tpmC / NOPM（窗口）**
- 驱动末次 **tpmC / NOPM（快照）**、**per Warehouse**

跨库对比（`generate_compare_report.py`）表头含 **峰值 tpmC / 平均 tpmC**。

```bash
python3 .cursor/skills/habenchmark-ha-report/scripts/generate_compare_report.py \
  --inputs generated/reports/<tpcc-a>,generated/reports/<tpcc-b> \
  --labels kaiwudb,mysql -o generated/reports/compare-tpcc-wh1000/
```
