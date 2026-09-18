# 跨库性能对比报告

- **生成时间**：2026-08-17 09:02:25 +0800
- **样本数**：7

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 压测场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 TPS | 平均 TPS | 峰值 tpmC | 平均 tpmC | 平均 SQL ops/s | 峰值 SQL ops/s | SELECT/INSERT/UPDATE/DELETE avg | 语句延迟 Max avg/peak ms | 语句条数 | RTO | RPO(行) | 校验 | 故障类型 | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| PostgreSQL | PostgreSQL | TPC-C · 压力 · wh=1 | 压力测试（不限速，测极限吞吐） | sutThreads=4 | 10.110.105.75:5432 | 1.1 s（跳过灌数，仅检查已有 schema） | 1 仓（TPC-C warehouses） | — | — | — | 3.0 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（TPS 1139.3） | [report.html](/data/fyx/benchmark/generated/reports/tpcc-postgresql-wh1-mock-1m-20260817005102/report.html) |
| MySQL | MySQL | TPC-C · 压力 · wh=1 | 压力测试（不限速，测极限吞吐） | sutThreads=4 | 10.110.105.75:3306 | 1.0 s（跳过灌数，仅检查已有 schema） | 1 仓（TPC-C warehouses） | — | — | — | 7.0 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（TPS 464.6） | [report.html](/data/fyx/benchmark/generated/reports/tpcc-mysql-wh1-mock-1m-20260817005237/report.html) |
| TiDB | TiDB | TPC-C · 压力 · wh=1 | 压力测试（不限速，测极限吞吐） | sutThreads=4 | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 | 3.6 s（跳过灌数，仅检查已有 schema） | 1 仓（TPC-C warehouses） | — | — | — | 3.0 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（TPS 91.5） | [report.html](/data/fyx/benchmark/generated/reports/tpcc-tidb-wh1-mock-1m-20260817005411/report.html) |
| KaiwuDB | KaiwuDB | TPC-C · 压力 · wh=1 | 压力测试（不限速，测极限吞吐） | sutThreads=4 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | 3.0 s（跳过灌数，仅检查已有 schema） | 1 仓（TPC-C warehouses） | — | — | — | 1.0 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（TPS 63.3） | [report.html](/data/fyx/benchmark/generated/reports/tpcc-kaiwudb-wh1-mock-1m-20260817005554/report.html) |
| OceanBase | OceanBase | TPC-C · 压力 · wh=1 | 压力测试（不限速，测极限吞吐） | sutThreads=4 | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 | 3.0 s（跳过灌数，仅检查已有 schema） | 1 仓（TPC-C warehouses） | — | — | — | — | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（TPS 103.5） | [report.html](/data/fyx/benchmark/generated/reports/tpcc-oceanbase-wh1-mock-1m-20260817005734/report.html) |
| CockroachDB | CockroachDB | TPC-C · 压力 · wh=1 | 压力测试（不限速，测极限吞吐） | sutThreads=4 | 10.110.105.75:26367, 10.110.105.76:26368, 10.110.105.77:26369 | 3.0 s（跳过灌数，仅检查已有 schema） | 1 仓（TPC-C warehouses） | — | — | — | 1.0 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（TPS 86.1） | [report.html](/data/fyx/benchmark/generated/reports/tpcc-cockroachdb-wh1-mock-1m-20260817005916/report.html) |
| Yugabyte | YugabyteDB | TPC-C · 压力 · wh=1 | 压力测试（不限速，测极限吞吐） | sutThreads=4 | 10.110.105.75:5433, 10.110.105.76:5433, 10.110.105.77:5433 | 3.0 s（跳过灌数，仅检查已有 schema） | 1 仓（TPC-C warehouses） | — | — | — | 1.0 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过 | [report.html](/data/fyx/benchmark/generated/reports/tpcc-yugabyte-wh1-mock-1m-20260817010057/report.html) |

## 说明

- **峰值 / 平均 TPS**：压力报告取窗口 max/avg；稳态/HA 报告若无窗口则回退到 RTO 基线。
- **峰值 / 平均 tpmC**：TPC-C 的 New-Order/分钟（≡ NOPM）；无 TPC-C 数据时为 —。
- **SQL ops / 延迟**：来自单库 `driver_sql.json`（或报告内发压端 SQL 指标表）；mixed OLTP 时常 SQL ops > TPS。
- **语句条数**：来自单库 `statements.json`（发压端 JDBC 归一化语句）；无 sidecar 时为 0。
- **初始化**：PREPARING 墙钟时长。若标注「跳过灌数」表示库中已有 schema，本次未重新灌数（短耗时是检查开销，不是装数时间）。「含建表/灌数」才是真实装数。

## 主机资源使用对比（压测窗口）

| 库 / 标签 | 采集主机数 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- | --- |
| PostgreSQL | 1 | 5.1 / 6.5 | 5.7 / 5.7 | 3.98 KB/s · peak 3.99 KB/s | 18.15 MB/s · peak 26.77 MB/s |
| MySQL | 1 | 5.0 / 6.3 | 5.5 / 5.5 | 3.98 KB/s · peak 3.99 KB/s | 68.29 MB/s · peak 73.81 MB/s |
| TiDB | 3 | 3.3 / 4.6 | 4.4 / 5.6 | 195.18 KB/s · peak 8.22 MB/s | 5.05 MB/s · peak 8.01 MB/s |
| KaiwuDB | 3 | 3.9 / 6.6 | 4.5 / 5.7 | 4.74 KB/s · peak 34.20 KB/s | 8.04 MB/s · peak 23.64 MB/s |
| OceanBase | 3 | 2.0 / 4.2 | 4.4 / 5.5 | 13.96 KB/s · peak 59.70 KB/s | 3.85 MB/s · peak 14.76 MB/s |
| CockroachDB | 3 | 3.3 / 5.8 | 4.4 / 5.5 | 4.10 KB/s · peak 7.97 KB/s | 13.74 MB/s · peak 33.59 MB/s |
| Yugabyte | 3 | 0.8 / 1.8 | 4.4 / 5.4 | 3.98 KB/s · peak 3.99 KB/s | 1.72 MB/s · peak 18.96 MB/s |

CPU/内存/磁盘 IO 来自各单库 `host_metrics/*/metrics.csv`（跨主机样本合并后的 avg/max）。

## 数据目录占用对比

| 库 / 标签 | 初始目录 | 结束目录 | 目录增长 | 写入 IO（累计） | 压缩比 |
| --- | --- | --- | --- | --- | --- |
| PostgreSQL | 11.51 GB | 11.59 GB | 82.39 MB | 1.26 GB | 不适用（非纯 insert） |
| MySQL | 19.67 GB | 19.89 GB | 228.17 MB | 4.75 GB | 不适用（非纯 insert） |
| TiDB | 69.25 GB | 69.54 GB | 291.58 MB | 1.14 GB | 不适用（非纯 insert） |
| KaiwuDB | 9.53 GB | 9.55 GB | 14.14 MB | 1.80 GB | 不适用（非纯 insert） |
| OceanBase | 60.04 GB | 60.04 GB | 0 B | 899.30 MB | 不适用（非纯 insert） |
| CockroachDB | 11.61 GB | 11.62 GB | 18.34 MB | 3.12 GB | 不适用（非纯 insert） |
| Yugabyte | 7.28 GB | 7.28 GB | 41.19 KB | 338.72 MB | 不适用（非纯 insert） |

目录占用来自 `datadir_size.json`；mixed OLTP 不计算压缩比。写入 IO 为压测窗口磁盘写字节累计（有主机指标时）。

### OceanBase clog 说明

`clog` 是 redo/提交日志（类似 WAL），部署时 **预分配** 可达数百 GB/节点，不是业务数据。本批 ※ 为整树 `du`（含 clog），体积虚高；正式对比只看 `data/sstable` + `data/slog`。

## 节点硬件配置（摘自各库报告）

### PostgreSQL

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 41Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |

### MySQL

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 41Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |

### TiDB

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 42Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 28Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 29Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

### KaiwuDB

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 42Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 29Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 29Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

### OceanBase

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 41Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 29Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 29Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

### CockroachDB

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 41Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 28Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 29Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

### Yugabyte

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 41Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 28Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 29Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

## 语句统计（各库 Top by 平均延迟）

各输入目录均无 `statements.json`（或为空）。请确认实验结束时 UI 已保留 `/api/driver/statements`，且单库 `generate_ha_report.py` 写出了 sidecar。

## 单库报告索引

1. **PostgreSQL** — `tpcc-postgresql-wh1-mock-1m-20260817005102` — /data/fyx/benchmark/generated/reports/tpcc-postgresql-wh1-mock-1m-20260817005102/report.md
2. **MySQL** — `tpcc-mysql-wh1-mock-1m-20260817005237` — /data/fyx/benchmark/generated/reports/tpcc-mysql-wh1-mock-1m-20260817005237/report.md
3. **TiDB** — `tpcc-tidb-wh1-mock-1m-20260817005411` — /data/fyx/benchmark/generated/reports/tpcc-tidb-wh1-mock-1m-20260817005411/report.md
4. **KaiwuDB** — `tpcc-kaiwudb-wh1-mock-1m-20260817005554` — /data/fyx/benchmark/generated/reports/tpcc-kaiwudb-wh1-mock-1m-20260817005554/report.md
5. **OceanBase** — `tpcc-oceanbase-wh1-mock-1m-20260817005734` — /data/fyx/benchmark/generated/reports/tpcc-oceanbase-wh1-mock-1m-20260817005734/report.md
6. **CockroachDB** — `tpcc-cockroachdb-wh1-mock-1m-20260817005916` — /data/fyx/benchmark/generated/reports/tpcc-cockroachdb-wh1-mock-1m-20260817005916/report.md
7. **Yugabyte** — `tpcc-yugabyte-wh1-mock-1m-20260817010057` — /data/fyx/benchmark/generated/reports/tpcc-yugabyte-wh1-mock-1m-20260817010057/report.md
