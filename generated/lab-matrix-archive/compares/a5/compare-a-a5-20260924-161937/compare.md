# 跨库性能对比报告

- **生成时间**：2026-09-25 00:19:38 +0800
- **样本数**：7

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 压测场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 TPS（仅成功） | 平均 TPS（仅成功） | 平均 tpmC（仅成功） | Overall tpmC | 失败数（驱动） | 失败率（驱动） | 平均 SQL ops/s | 峰值 SQL ops/s | SELECT/INSERT/UPDATE/DELETE avg | 语句延迟 Max avg/peak ms | 语句条数 | RTO | RPO(行) | 校验 | 故障类型 | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| PostgreSQL | PostgreSQL | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:5432 | 3.6 s（跳过灌数，仅检查已有 schema） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 48205.2 | 35095.0 | — | — | — | — | 34473.5 | 59501.0 | 11989.9/8994.2/8992.8/4496.6 | 82.8/918.5 | 9 | — | 0 | PASS | — | 通过（峰值 TPS 48205.2，平均 TPS 35095.0） | [report.html](/data/fyx/habench/generated/reports/sysbench-postgresql-stress-64-1h-20260924074138/report.html) |
| MySQL | MySQL | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:3306 | 6.3 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 77620.9 | 51495.2 | — | — | — | — | 50613.9 | 90901.9 | 17605.6/13205.3/13201.3/6601.6 | 57.8/163.7 | 9 | — | 0 | PASS | — | 通过（峰值 TPS 77620.9，平均 TPS 51495.2） | [report.html](/data/fyx/habench/generated/reports/sysbench-mysql-stress-64-1h-20260924085503/report.html) |
| TiDB | TiDB | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 | 14.3 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 24630.1 | 22855.4 | — | — | — | — | 22425.6 | 28651.7 | 7799.4/5850.3/5850.1/2925.7 | 63.6/782.5 | 9 | — | 0 | PASS | — | 通过（峰值 TPS 24630.1，平均 TPS 22855.4） | [report.html](/data/fyx/habench/generated/reports/sysbench-tidb-stress-64-1h-20260924100915/report.html) |
| KaiwuDB | KaiwuDB | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | 40.1 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 7820.9 | 5851.1 | — | — | — | — | 5729.4 | 8639.6 | 1994.7/1490.7/1496.1/747.9 | 115.4/546.0 | 9 | — | 0 | PASS | — | 通过（峰值 TPS 7820.9，平均 TPS 5851.1） | [report.html](/data/fyx/habench/generated/reports/sysbench-kaiwudb-stress-64-1h-20260924112251/report.html) |
| OceanBase | OceanBase | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 | 8.7 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 11123.9 | 10687.4 | — | — | — | — | 10479.9 | 12952.4 | 3647.0/2730.8/2734.3/1368.0 | 176.7/1399.5 | 9 | — | 0 | PASS | — | 通过（峰值 TPS 11123.9，平均 TPS 10687.4） | [report.html](/data/fyx/habench/generated/reports/sysbench-oceanbase-stress-64-1h-20260924123653/report.html) |
| CockroachDB | CockroachDB | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:26367, 10.110.105.76:26368, 10.110.105.77:26369 | 31.6 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 43763.7 | 41417.7 | — | — | — | — | 40689.5 | 50526.1 | 14152.4/10615.6/10614.1/5307.4 | 20.2/58.5 | 9 | — | 0 | PASS | — | 通过（峰值 TPS 43763.7，平均 TPS 41417.7） | [report.html](/data/fyx/habench/generated/reports/sysbench-cockroachdb-stress-64-1h-20260924135011/report.html) |
| Yugabyte | YugabyteDB | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 64 | 10.110.105.75:5433, 10.110.105.76:5433, 10.110.105.77:5433 | 38.2 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 1381.0 | 502.7 | — | — | — | — | 484.9 | 1395.0 | 171.7/120.1/128.6/64.5 | 2086.9/4791.0 | 9 | — | 0 | PASS | — | 通过（峰值 TPS 1381.0，平均 TPS 502.7） | [report.html](/data/fyx/habench/generated/reports/sysbench-yugabyte-stress-64-1h-20260924150531/report.html) |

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
| PostgreSQL | 1 | 11.5 / 14.9 | 19.5 / 19.6 | 9.31 KB/s · peak 641.21 KB/s | 57.80 MB/s · peak 157.86 MB/s |
| MySQL | 1 | 25.9 / 30.2 | 19.4 / 19.6 | 3.99 KB/s · peak 4.39 KB/s | 140.22 MB/s · peak 156.30 MB/s |
| TiDB | 3 | 22.9 / 33.0 | 39.2 / 49.5 | 12.22 KB/s · peak 4.28 MB/s | 33.01 MB/s · peak 92.80 MB/s |
| KaiwuDB | 3 | 8.0 / 13.3 | 38.8 / 49.7 | 15.87 KB/s · peak 3.88 MB/s | 13.08 MB/s · peak 44.55 MB/s |
| OceanBase | 3 | 5.6 / 9.7 | 38.8 / 48.9 | 1.07 MB/s · peak 17.03 MB/s | 19.59 MB/s · peak 32.22 MB/s |
| CockroachDB | 3 | 32.4 / 48.7 | 39.0 / 49.2 | 136.15 KB/s · peak 29.09 MB/s | 87.72 MB/s · peak 105.28 MB/s |
| Yugabyte | 3 | 6.3 / 10.5 | 38.8 / 49.2 | 17.47 KB/s · peak 5.91 MB/s | 3.65 MB/s · peak 14.87 MB/s |

CPU/内存/磁盘 IO 来自各单库 `host_metrics/*/metrics.csv`（跨主机样本合并后的 avg/max）。

## 数据目录占用对比

| 库 / 标签 | 初始目录 | 结束目录 | 目录增长 | 写入 IO（累计） | 压缩比 |
| --- | --- | --- | --- | --- | --- |
| PostgreSQL | 0 B | 0 B | 0 B | 197.96 GB | 不适用（非纯 insert） |
| MySQL | 0 B | 0 B | 0 B | 479.40 GB | 不适用（非纯 insert） |
| TiDB | 0 B | 0 B | 0 B | 339.69 GB | 不适用（非纯 insert） |
| KaiwuDB | 0 B | 0 B | 0 B | 134.16 GB | 不适用（非纯 insert） |
| OceanBase | 0 B | 0 B | 0 B | 201.30 GB | 不适用（非纯 insert） |
| CockroachDB | 0 B | 0 B | 0 B | 902.64 GB | 不适用（非纯 insert） |
| Yugabyte | 0 B | 0 B | 0 B | 37.48 GB | 不适用（非纯 insert） |

目录占用来自 `datadir_size.json`；mixed OLTP 不计算压缩比。写入 IO 为压测窗口磁盘写字节累计（有主机指标时）。

### OceanBase clog 说明

`clog` 是 redo/提交日志（类似 WAL），部署时 **预分配** 可达数百 GB/节点，不是业务数据。本批 ※ 为整树 `du`（含 clog），体积虚高；正式对比只看 `data/sstable` + `data/slog`。

## 节点硬件配置（摘自各库报告）

### PostgreSQL

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 147Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |

### MySQL

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 146Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |

### TiDB

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 153Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 365Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 373Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

### KaiwuDB

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 149Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 360Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 369Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

### OceanBase

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 148Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 360Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 368Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

### CockroachDB

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 150Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 362Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 370Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

### Yugabyte

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 148Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 360Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 368Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

## 语句统计（各库 Top by 平均延迟）

### PostgreSQL（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 39886080 | 0 | — | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 6651398 | 0 | — | 0.2 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 6653185 | 0 | — | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 19952464 | 0 | — | 0.2 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 6655164 | 0 | — | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 19961428 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 19954372 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 13307752 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |
| — | 19957999 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### MySQL（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 58866725 | 0 | — | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 9818846 | 0 | — | 0.1 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 29449436 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 9816918 | 0 | — | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 29446939 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 19635360 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |
| — | 29442494 | 0 | — | 0.1 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 29436568 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| — | 9816916 | 0 | — | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### TiDB（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 26214407 | 0 | — | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 4374104 | 0 | — | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 4376386 | 0 | — | 0.3 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 4375837 | 0 | — | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 13120992 | 0 | — | 0.3 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 13126582 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 13126338 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 13122657 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| — | 8752613 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### KaiwuDB（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 6649100 | 0 | — | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 1113619 | 0 | — | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 1115435 | 0 | — | 1.2 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 3343382 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| — | 3344624 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 1113126 | 0 | — | 0.1 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 3342408 | 0 | — | 1.2 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 3344119 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 2231506 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### OceanBase（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 12170727 | 0 | — | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 2032667 | 0 | — | 0.1 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 2037259 | 0 | — | 0.7 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 2035483 | 0 | — | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 6103526 | 0 | — | 0.6 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 6106130 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 6104542 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 4071630 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |
| — | 6100944 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### CockroachDB（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 48067982 | 0 | — | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 8016515 | 0 | — | 0.2 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 8016395 | 0 | — | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 8018158 | 0 | — | 0.0 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 24046769 | 0 | — | 0.2 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 24048798 | 0 | — | 0.0 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 24042651 | 0 | — | 0.0 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| — | 24050804 | 0 | — | 0.0 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 16033319 | 0 | — | 0.0 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### Yugabyte（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 279282 | 0 | — | 14.1 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 93224 | 0 | — | 1.1 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 93478 | 0 | — | 14.3 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| — | 92869 | 0 | — | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| — | 519954 | 0 | — | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| — | 279170 | 0 | — | 0.1 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| — | 280218 | 0 | — | 0.1 | `DELETE FROM sbtest? WHERE id = ?` |
| — | 279120 | 0 | — | 0.1 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| — | 186571 | 0 | — | 0.1 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

## 单库报告索引

1. **PostgreSQL** — `sysbench-postgresql-stress-64-1h-20260924074138` — /data/fyx/habench/generated/reports/sysbench-postgresql-stress-64-1h-20260924074138/report.md
2. **MySQL** — `sysbench-mysql-stress-64-1h-20260924085503` — /data/fyx/habench/generated/reports/sysbench-mysql-stress-64-1h-20260924085503/report.md
3. **TiDB** — `sysbench-tidb-stress-64-1h-20260924100915` — /data/fyx/habench/generated/reports/sysbench-tidb-stress-64-1h-20260924100915/report.md
4. **KaiwuDB** — `sysbench-kaiwudb-stress-64-1h-20260924112251` — /data/fyx/habench/generated/reports/sysbench-kaiwudb-stress-64-1h-20260924112251/report.md
5. **OceanBase** — `sysbench-oceanbase-stress-64-1h-20260924123653` — /data/fyx/habench/generated/reports/sysbench-oceanbase-stress-64-1h-20260924123653/report.md
6. **CockroachDB** — `sysbench-cockroachdb-stress-64-1h-20260924135011` — /data/fyx/habench/generated/reports/sysbench-cockroachdb-stress-64-1h-20260924135011/report.md
7. **Yugabyte** — `sysbench-yugabyte-stress-64-1h-20260924150531` — /data/fyx/habench/generated/reports/sysbench-yugabyte-stress-64-1h-20260924150531/report.md
