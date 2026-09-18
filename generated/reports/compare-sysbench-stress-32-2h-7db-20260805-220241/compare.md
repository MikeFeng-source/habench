# 跨库性能对比报告

- **生成时间**：2026-08-05 22:02:42 +0800
- **样本数**：7

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 TPS | 平均 TPS | 峰值 tpmC | 平均 tpmC | 平均 SQL ops/s | 峰值 SQL ops/s | SELECT/INSERT/UPDATE/DELETE avg | 延迟 Max avg/peak ms | 语句条数 | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| PostgreSQL | PostgreSQL | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:5432 | 10.5 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 2050.6 | 1550.8 | — | — | 1524.7 | 2380.3 | 532.0/394.3/398.9/199.5 | 98.2/1318.0 | 9 | 峰值 TPS 2050.6 · 平均 TPS 1550.8 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-postgresql-stress-32-2h-20260805075810/report.html) |
| MySQL | MySQL | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:3306 | 25.5 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 2073.0 | 1658.2 | — | — | 1626.6 | 2403.2 | 567.5/420.9/425.4/212.8 | 90.1/1300.5 | 9 | 峰值 TPS 2073.0 · 平均 TPS 1658.2 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-mysql-stress-32-2h-20260805095720/report.html) |
| TiDB | TiDB | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 | 25.8 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1907.4 | 1482.8 | — | — | 1453.4 | 2229.2 | 507.2/375.7/380.3/190.2 | 99.1/2303.5 | 9 | 峰值 TPS 1907.4 · 平均 TPS 1482.8 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-tidb-stress-32-2h-20260805115636/report.html) |
| KaiwuDB | KaiwuDB | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | 34.7 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1851.8 | 1269.3 | — | — | 1252.4 | 2155.7 | 437.4/323.2/327.7/164.1 | 144.5/2480.5 | 9 | 峰值 TPS 1851.8 · 平均 TPS 1269.3 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-kaiwudb-stress-32-2h-20260805135558/report.html) |
| OceanBase | OceanBase | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 | 22.1 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1791.6 | 1204.4 | — | — | 1185.5 | 2104.1 | 414.1/305.8/310.4/155.5 | 190.2/8436.0 | 9 | 峰值 TPS 1791.6 · 平均 TPS 1204.4 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-oceanbase-stress-32-2h-20260805155528/report.html) |
| CockroachDB | CockroachDB | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:26367, 10.110.105.76:26368, 10.110.105.77:26369 | 36.3 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1808.7 | 1586.9 | — | — | 1353.5 | 1882.3 | 480.3/334.3/358.5/180.3 | 89.4/1409.5 | 9 | 峰值 TPS 1808.7 · 平均 TPS 1586.9 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-cockroachdb-stress-32-2h-20260805175446/report.html) |
| Yugabyte | YugabyteDB | sysbench | 压力测试（不限速，测极限吞吐） | 32 | 10.110.105.75:5433, 10.110.105.76:5433, 10.110.105.77:5433 | 39.8 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1071.3 | 627.1 | — | — | 611.6 | 1222.1 | 215.2/155.0/160.8/80.6 | 254.7/1311.5 | 9 | 峰值 TPS 1071.3 · 平均 TPS 627.1 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-yugabyte-stress-32-2h-20260805195416/report.html) |

## 说明

- **峰值 / 平均 TPS**：压力报告取窗口 max/avg；稳态/HA 报告若无窗口则回退到 RTO 基线。
- **峰值 / 平均 tpmC**：TPC-C 的 New-Order/分钟（≡ NOPM）；无 TPC-C 数据时为 —。
- **SQL ops / 延迟**：来自单库 `driver_sql.json`（或报告内发压端 SQL 指标表）；mixed OLTP 时常 SQL ops > TPS。
- **语句条数**：来自单库 `statements.json`（发压端 JDBC 归一化语句）；无 sidecar 时为 0。
- **初始化**：PREPARING 墙钟时长。若标注「跳过灌数」表示库中已有 schema，本次未重新灌数（短耗时是检查开销，不是装数时间）。「含建表/灌数」才是真实装数。

## TPS 叠加图（相对时间对齐）

![TPS overlay](./tps_overlay.png)

粗线为约 3 分钟中心滑动均值（默认）；可用 `--overlay-smooth-window N` 调整，`--overlay-raw` 关闭平滑。

## 主机资源使用对比（压测窗口）

| 库 / 标签 | 采集主机数 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- | --- |
| PostgreSQL | 1 | 1.1 / 2.4 | 4.6 / 4.7 | 6.06 KB/s · peak 977.75 KB/s | 4.66 MB/s · peak 9.72 MB/s |
| MySQL | 1 | 1.4 / 3.0 | 4.6 / 4.7 | 66.41 KB/s · peak 25.74 MB/s | 17.34 MB/s · peak 25.10 MB/s |
| TiDB | 3 | 2.1 / 3.6 | 3.2 / 4.7 | 4.36 KB/s · peak 517.79 KB/s | 4.59 MB/s · peak 28.73 MB/s |
| KaiwuDB | 3 | 2.5 / 4.5 | 3.3 / 4.7 | 5.49 KB/s · peak 1.31 MB/s | 5.11 MB/s · peak 21.37 MB/s |
| OceanBase | 3 | 1.7 / 4.6 | 3.3 / 4.7 | 124.44 KB/s · peak 13.80 MB/s | 5.56 MB/s · peak 21.45 MB/s |
| CockroachDB | 3 | 2.5 / 4.1 | 3.3 / 4.8 | 8.33 KB/s · peak 1.98 MB/s | 8.78 MB/s · peak 16.89 MB/s |
| Yugabyte | 3 | 6.6 / 15.3 | 3.3 / 4.9 | 14.40 KB/s · peak 9.59 MB/s | 2.83 MB/s · peak 15.03 MB/s |

CPU/内存/磁盘 IO 来自各单库 `host_metrics/*/metrics.csv`（跨主机样本合并后的 avg/max）。

## 数据目录占用对比

| 库 / 标签 | 初始目录 | 结束目录 | 目录增长 | 写入 IO（累计） | 压缩比 |
| --- | --- | --- | --- | --- | --- |
| PostgreSQL | 1.62 GB | 2.41 GB | 808.17 MB | 32.34 GB | 不适用（非纯 insert） |
| MySQL | 7.08 GB | 9.61 GB | 2.53 GB | 120.28 GB | 不适用（非纯 insert） |
| TiDB | 57.67 GB | 63.81 GB | 6.14 GB | 95.60 GB | 不适用（非纯 insert） |
| KaiwuDB | 3.47 GB | 3.92 GB | 463.07 MB | 106.34 GB | 不适用（非纯 insert） |
| OceanBase | 60.07 GB | 60.07 GB | 1.27 MB | 115.58 GB | 不适用（非纯 insert） |
| CockroachDB | 11.02 GB | 11.50 GB | 483.48 MB | 182.64 GB | 不适用（非纯 insert） |
| Yugabyte | 3.65 GB | 6.93 GB | 3.27 GB | 63.39 GB | 不适用（非纯 insert） |

目录占用来自 `datadir_size.json`；mixed OLTP 不计算压缩比。写入 IO 为压测窗口磁盘写字节累计（有主机指标时）。

### OceanBase clog 说明

`clog` 是 redo/提交日志（类似 WAL），部署时 **预分配** 可达数百 GB/节点，不是业务数据。本批 ※ 为整树 `du`（含 clog），体积虚高；正式对比只看 `data/sstable` + `data/slog`。

## 节点硬件配置（摘自各库报告）

### PostgreSQL

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 34Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |

### MySQL

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 34Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |

### TiDB

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 35Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 19Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 19Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

### KaiwuDB

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 35Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 19Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 19Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

### OceanBase

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 35Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 19Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 18Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

### CockroachDB

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 35Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 19Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 19Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

### Yugabyte

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | ?C | — | — |
| 10.110.105.76 | ?C | — | — |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 19Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

## 语句统计（各库 Top by 平均延迟）

### PostgreSQL（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 553729 | 0 | 18.5 | 2.4 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 1662037 | 0 | 18.5 | 2.4 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 3283340 | 0 | 17.5 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| SELECT | 553154 | 0 | 17.3 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 552979 | 0 | 17.3 | 0.2 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 1660766 | 0 | 17.2 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| DELETE | 1662054 | 0 | 17.0 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| UPDATE | 1661171 | 0 | 17.0 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 1109086 | 0 | 16.9 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### MySQL（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| INSERT | 3501238 | 0 | 17.1 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| SELECT | 590088 | 0 | 17.0 | 2.3 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 1771478 | 0 | 16.8 | 2.2 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 589374 | 0 | 16.0 | 0.2 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 1769773 | 0 | 15.9 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| SELECT | 589748 | 0 | 15.8 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 1769860 | 0 | 15.8 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| DELETE | 1770872 | 0 | 15.7 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 1181164 | 0 | 15.7 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### TiDB（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 528396 | 0 | 19.7 | 2.5 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 1585993 | 0 | 19.6 | 2.5 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 3131300 | 0 | 18.8 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| SELECT | 527525 | 0 | 18.5 | 0.2 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 527900 | 0 | 18.3 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 1584431 | 0 | 17.8 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| DELETE | 1585939 | 0 | 17.6 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| UPDATE | 1584671 | 0 | 17.6 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 1058541 | 0 | 17.0 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### KaiwuDB（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 453468 | 0 | 22.9 | 3.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 1361423 | 0 | 22.0 | 2.9 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 2681616 | 0 | 21.8 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| SELECT | 453578 | 0 | 21.6 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 1359949 | 0 | 21.5 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| UPDATE | 1359466 | 0 | 21.4 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 452642 | 0 | 20.9 | 0.2 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| DELETE | 1361124 | 0 | 20.5 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 908899 | 0 | 20.3 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### OceanBase（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 429957 | 0 | 24.2 | 3.1 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 1290389 | 0 | 24.0 | 3.1 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 428658 | 0 | 22.7 | 0.2 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 429796 | 0 | 22.6 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 1289002 | 0 | 22.5 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| UPDATE | 1288606 | 0 | 22.4 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| DELETE | 1289989 | 0 | 22.3 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 861015 | 0 | 22.3 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |
| INSERT | 2539289 | 0 | 22.2 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### CockroachDB（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 500822 | 65809 | 18.5 | 2.7 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 1504023 | 196874 | 18.3 | 2.6 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 2789433 | 374826 | 17.8 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| SELECT | 499972 | 66008 | 17.2 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 499705 | 66104 | 17.2 | 0.2 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 1489059 | 209969 | 16.8 | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| UPDATE | 1503356 | 195922 | 16.7 | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| DELETE | 1504414 | 196099 | 16.6 | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 1003882 | 130588 | 16.3 | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### Yugabyte（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 178439 | 2 | 125.1 | 7.5 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 533929 | 4 | 125.0 | 7.4 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 178287 | 1 | 121.7 | 0.6 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 177844 | 2 | 119.6 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 1026610 | 4 | 16.2 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| UPDATE | 532357 | 7 | 15.8 | 0.1 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| DELETE | 533911 | 2 | 15.2 | 0.1 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 357887 | 4 | 15.2 | 0.1 | `SELECT c FROM sbtest? WHERE id = ?` |
| UPDATE | 533158 | 6 | 15.2 | 0.1 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

## 单库报告索引

1. **PostgreSQL** — `sysbench-postgresql-stress-32-2h-20260805075810` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-postgresql-stress-32-2h-20260805075810/report.md
2. **MySQL** — `sysbench-mysql-stress-32-2h-20260805095720` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-mysql-stress-32-2h-20260805095720/report.md
3. **TiDB** — `sysbench-tidb-stress-32-2h-20260805115636` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-tidb-stress-32-2h-20260805115636/report.md
4. **KaiwuDB** — `sysbench-kaiwudb-stress-32-2h-20260805135558` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-kaiwudb-stress-32-2h-20260805135558/report.md
5. **OceanBase** — `sysbench-oceanbase-stress-32-2h-20260805155528` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-oceanbase-stress-32-2h-20260805155528/report.md
6. **CockroachDB** — `sysbench-cockroachdb-stress-32-2h-20260805175446` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-cockroachdb-stress-32-2h-20260805175446/report.md
7. **Yugabyte** — `sysbench-yugabyte-stress-32-2h-20260805195416` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-yugabyte-stress-32-2h-20260805195416/report.md
