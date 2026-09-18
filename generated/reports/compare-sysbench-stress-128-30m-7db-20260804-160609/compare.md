# 跨库性能对比报告

- **生成时间**：2026-08-04 16:06:10 +0800
- **样本数**：7

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 TPS | 平均 TPS | 峰值 tpmC | 平均 tpmC | 平均 SQL ops/s | 峰值 SQL ops/s | SELECT/INSERT/UPDATE/DELETE avg | 延迟 Max avg/peak ms | 语句条数 | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| postgresql | PostgreSQL | sysbench | 压力测试（不限速，测极限吞吐） | 128 | 10.110.105.75:5432 | 48.6 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 2667.6 | 656.3 | — | — | 641.9 | 3132.0 | 230.0/153.5/172.0/86.4 | 1068.6/5404.5 | 9 | 峰值 TPS 2667.6 · 平均 TPS 656.3 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-postgresql-stress-128-30m-20260804095643/report.html) |
| mysql | MySQL | sysbench | 压力测试（不限速，测极限吞吐） | 128 | 10.110.105.75:3306 | 33.0 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 3346.4 | 1042.3 | — | — | 1010.4 | 4229.4 | 358.2/249.4/267.9/134.8 | 1060.2/9658.5 | 9 | 峰值 TPS 3346.4 · 平均 TPS 1042.3 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-mysql-stress-128-30m-20260804102639/report.html) |
| tidb | TiDB | sysbench | 压力测试（不限速，测极限吞吐） | 128 | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 | 48.1 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 2624.5 | 958.2 | — | — | 931.0 | 3198.6 | 330.5/228.9/247.2/124.3 | 1382.6/17786.5 | 9 | 峰值 TPS 2624.5 · 平均 TPS 958.2 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-tidb-stress-128-30m-20260804105602/report.html) |
| kaiwudb | KaiwuDB | sysbench | 压力测试（不限速，测极限吞吐） | 128 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | 57.7 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 3898.5 | 1404.2 | — | — | 1351.0 | 4618.4 | 476.4/338.3/357.1/179.1 | 1252.8/29649.0 | 9 | 峰值 TPS 3898.5 · 平均 TPS 1404.2 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-kaiwudb-stress-128-30m-20260804123053/report.html) |
| oceanbase | OceanBase | sysbench | 压力测试（不限速，测极限吞吐） | 128 | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 | 50.7 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 4802.2 | 2186.4 | — | — | 2198.9 | 5750.9 | 771.4/558.9/578.9/289.7 | 1406.5/20168.3 | 9 | 峰值 TPS 4802.2 · 平均 TPS 2186.4 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-oceanbase-stress-128-30m-20260804130104/report.html) |
| cockroachdb | CockroachDB | sysbench | 压力测试（不限速，测极限吞吐） | 128 | 10.110.105.75:26367, 10.110.105.76:26368, 10.110.105.77:26369 | 43.4 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 3751.6 | 2204.7 | — | — | 1592.0 | 3082.6 | 577.9/365.8/431.3/217.0 | 1140.5/23107.0 | 9 | 峰值 TPS 3751.6 · 平均 TPS 2204.7 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-cockroachdb-stress-128-30m-20260804133051/report.html) |
| yugabyte | YugabyteDB | sysbench | 压力测试（不限速，测极限吞吐） | 128 | 10.110.105.75:5433, 10.110.105.76:5433, 10.110.105.77:5433 | 56.3 s（含建表/灌数） | 4 表 × 10000 行/表 ≈ 40,000 行（schema 灌数） | 2065.9 | 587.2 | — | — | 570.5 | 2260.1 | 204.7/135.2/153.5/77.1 | 959.9/5668.0 | 9 | 峰值 TPS 2065.9 · 平均 TPS 587.2 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-yugabyte-stress-128-30m-20260804150423/report.html) |

## 说明

- **峰值 / 平均 TPS**：压力报告取窗口 max/avg；稳态/HA 报告若无窗口则回退到 RTO 基线。
- **峰值 / 平均 tpmC**：TPC-C 的 New-Order/分钟（≡ NOPM）；无 TPC-C 数据时为 —。
- **SQL ops / 延迟**：来自单库 `driver_sql.json`（或报告内发压端 SQL 指标表）；mixed OLTP 时常 SQL ops > TPS。
- **语句条数**：来自单库 `statements.json`（发压端 JDBC 归一化语句）；无 sidecar 时为 0。
- **初始化**：PREPARING 墙钟时长。若标注「跳过灌数」表示库中已有 schema，本次未重新灌数（短耗时是检查开销，不是装数时间）。「含建表/灌数」才是真实装数。

## TPS 叠加图（相对时间对齐）

![TPS overlay](./tps_overlay.png)

## 主机资源使用对比（压测窗口）

| 库 / 标签 | 采集主机数 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- | --- |
| postgresql | 1 | 2.1 / 4.2 | 4.8 / 5.1 | 302.91 KB/s · peak 27.04 MB/s | 3.40 MB/s · peak 20.63 MB/s |
| mysql | 1 | 2.3 / 3.9 | 4.8 / 5.3 | 0 B/s · peak 0 B/s | 106.86 KB/s · peak 616.67 KB/s |
| tidb | 3 | 2.1 / 4.7 | 3.3 / 5.2 | 2.68 KB/s · peak 8.78 KB/s | 2.50 MB/s · peak 27.14 MB/s |
| kaiwudb | 1 | 4.5 / 8.5 | 5.0 / 5.7 | 4.00 KB/s · peak 4.39 KB/s | 9.85 MB/s · peak 38.65 MB/s |
| oceanbase | 1 | 2.4 / 3.8 | 4.9 / 5.3 | 84.55 KB/s · peak 2.85 MB/s | 8.40 MB/s · peak 21.48 MB/s |
| cockroachdb | 1 | 4.2 / 6.0 | 5.1 / 5.7 | 29.00 KB/s · peak 1.83 MB/s | 12.74 MB/s · peak 21.50 MB/s |
| yugabyte | 1 | 4.1 / 14.7 | 4.5 / 4.5 | 4.00 KB/s · peak 4.39 KB/s | 2.55 MB/s · peak 6.50 MB/s |

CPU/内存/磁盘 IO 来自各单库 `host_metrics/*/metrics.csv`（跨主机样本合并后的 avg/max）。

## 数据目录占用对比

| 库 / 标签 | 初始目录 | 结束目录 | 目录增长 | 写入 IO（累计） | 压缩比 |
| --- | --- | --- | --- | --- | --- |
| postgresql | 1.60 GB | 1.61 GB | 9.34 MB | 5.67 GB | 不适用（非纯 insert） |
| mysql | 路径无效（/data/fyx/ssd/mysql） | 路径无效（/data/fyx/ssd/mysql） | — | 177.25 MB | — |
| tidb | 路径无效（/data/fyx/ssd/tidb） | 路径无效（/data/fyx/ssd/tidb） | — | 12.59 GB | — |
| kaiwudb | 3.92 GB | 3.95 GB | 33.25 MB | 16.48 GB | 不适用（非纯 insert） |
| oceanbase | 1006.75 GB ※ | 1006.75 GB ※ | 196.00 KB | 14.06 GB | 不适用（非纯 insert） |
| cockroachdb | 10.83 GB | 10.92 GB | 96.88 MB | 21.28 GB | 不适用（非纯 insert） |
| yugabyte | 1.69 GB | 4.69 GB | 3.00 GB | 4.26 GB | 不适用（非纯 insert） |

目录占用来自 `datadir_size.json`；mixed OLTP 不计算压缩比。写入 IO 为压测窗口磁盘写字节累计（有主机指标时）。
以下库目录字节为 0 但写入 IO > 0，判定为 **data_paths_hint 路径不存在/错误**（本批：mysql, tidb）；历史 before/after 无法回补，需修正 `config/db-capabilities.yaml` 后重跑采集。

### OceanBase clog 说明

`clog`（Commit Log）是 OceanBase 的提交/redo 日志，对应 PostgreSQL WAL、MySQL redo，用于事务持久化与复制；**不是业务表数据目录**。

实验室 `redo_dir` 落在 `/data/fyx/ssd/oceanbase/logs`。其中 `logs/clog/log_pool` 在部署时按规格 **预分配** 大量定长文件（常见为数千个 × 64MB，单节点可达数百 GB）。对整树 `/data/fyx/ssd/oceanbase` 做 `du` 会把该池算进「目录占用」，导致初始/结束体积虚高（本批约 TB 级），而压测窗口内目录增长往往只有 KB～MB 级（池容量几乎不变）；磁盘写入 IO 仍会累加，因为写发生在已预分配文件内。

- **正式对比口径**：只统计 `data/sstable` + `data/slog`（已写入 `config/db-capabilities.yaml`）。
- **表中 ※**：表示本批仍按整树采集，含 clog 预分配，**不表示压测写满了 TB 级数据**。
- 若认为单节点数百 GB redo 过大，属于部署时 log disk 规格问题，与本次 sysbench 目录统计异常是两回事。

## 节点硬件配置（摘自各库报告）

### postgresql

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 36Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |

### mysql

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 34Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |

### tidb

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 37Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 19Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | ?C | — | — |

### kaiwudb

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 36Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 19Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 19Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

### oceanbase

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 36Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 19Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 19Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

### cockroachdb

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 37Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 19Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 20Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

### yugabyte

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 34Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5… |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 18Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4… |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 19Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGIC… |

## 语句统计（各库 Top by 平均延迟）

### postgresql（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 57408 | 0 | 208.4 | 23.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 170015 | 0 | 206.4 | 23.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 56633 | 0 | 170.3 | 1.6 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 169716 | 0 | 167.9 | 0.2 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| DELETE | 170757 | 0 | 167.8 | 0.2 | `DELETE FROM sbtest? WHERE id = ?` |
| UPDATE | 170229 | 0 | 166.8 | 0.2 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| SELECT | 56623 | 0 | 166.7 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 302331 | 0 | 166.2 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| SELECT | 113848 | 0 | 165.7 | 0.2 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### mysql（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 91239 | 0 | 126.3 | 14.7 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 270658 | 0 | 125.1 | 14.7 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 90844 | 0 | 105.1 | 1.1 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| DELETE | 272355 | 0 | 104.1 | 0.1 | `DELETE FROM sbtest? WHERE id = ?` |
| UPDATE | 270968 | 0 | 103.8 | 0.1 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| SELECT | 181057 | 0 | 103.2 | 0.1 | `SELECT c FROM sbtest? WHERE id = ?` |
| UPDATE | 270694 | 0 | 102.9 | 0.1 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 90077 | 0 | 102.7 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 504711 | 0 | 99.4 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### tidb（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 84227 | 0 | 153.7 | 15.9 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 249420 | 0 | 152.4 | 15.9 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 83682 | 0 | 123.1 | 1.2 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 249431 | 0 | 120.5 | 0.2 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 83010 | 0 | 120.3 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 462081 | 0 | 120.1 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| UPDATE | 249497 | 0 | 119.6 | 0.2 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| DELETE | 250994 | 0 | 119.4 | 0.2 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 166810 | 0 | 116.7 | 0.2 | `SELECT c FROM sbtest? WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### kaiwudb（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 122812 | 0 | 100.9 | 10.9 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 365239 | 0 | 99.9 | 10.9 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 121681 | 0 | 78.3 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 365400 | 0 | 78.2 | 0.1 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| UPDATE | 366130 | 0 | 78.0 | 0.1 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| SELECT | 122273 | 0 | 77.1 | 0.8 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| DELETE | 366782 | 0 | 76.8 | 0.1 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 244093 | 0 | 75.7 | 0.1 | `SELECT c FROM sbtest? WHERE id = ?` |
| INSERT | 693547 | 0 | 72.0 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### oceanbase（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 190192 | 0 | 64.5 | 7.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 568933 | 0 | 63.0 | 7.0 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 189889 | 0 | 48.9 | 0.5 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| UPDATE | 569486 | 0 | 48.6 | 0.1 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| UPDATE | 569923 | 0 | 48.4 | 0.1 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| DELETE | 570252 | 0 | 48.2 | 0.1 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 189340 | 0 | 48.2 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 380080 | 0 | 47.8 | 0.1 | `SELECT c FROM sbtest? WHERE id = ?` |
| INSERT | 1100259 | 0 | 41.2 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### cockroachdb（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 144832 | 45992 | 80.5 | 9.2 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 433838 | 137594 | 80.1 | 9.1 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 144896 | 45711 | 50.9 | 0.7 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 144263 | 45854 | 50.4 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| INSERT | 731767 | 235806 | 50.2 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |
| UPDATE | 429326 | 142433 | 49.7 | 0.1 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| DELETE | 435194 | 137164 | 49.5 | 0.1 | `DELETE FROM sbtest? WHERE id = ?` |
| SELECT | 290463 | 91237 | 49.3 | 0.1 | `SELECT c FROM sbtest? WHERE id = ?` |
| UPDATE | 435243 | 136905 | 49.3 | 0.1 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

### yugabyte（共 9 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| SELECT | 154624 | 0 | 257.4 | 25.2 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 52277 | 0 | 256.7 | 25.1 | `SELECT c FROM sbtest? WHERE id BETWEEN ? AND ? ORDER BY c` |
| SELECT | 51502 | 0 | 230.4 | 1.6 | `SELECT DISTINCT c FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 51441 | 0 | 222.5 | 1.0 | `SELECT SUM(k) FROM sbtest? WHERE id BETWEEN ? AND ?` |
| SELECT | 103366 | 0 | 175.8 | 0.3 | `SELECT c FROM sbtest? WHERE id = ?` |
| DELETE | 155543 | 0 | 173.5 | 0.3 | `DELETE FROM sbtest? WHERE id = ?` |
| UPDATE | 154774 | 0 | 173.5 | 0.3 | `UPDATE sbtest? SET k = k + 1 WHERE id = ?` |
| UPDATE | 155023 | 0 | 173.4 | 0.3 | `UPDATE sbtest? SET c = ? WHERE id = ?` |
| INSERT | 272186 | 0 | 167.0 | 1.0 | `INSERT INTO sbtest? (id, k, c, pad) VALUES (?, ?, ?, ?)` |

共 9 条归一化语句；上表展示延迟最高的 9 条。

## 单库报告索引

1. **postgresql** — `sysbench-postgresql-stress-128-30m-20260804095643` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-postgresql-stress-128-30m-20260804095643/report.md
2. **mysql** — `sysbench-mysql-stress-128-30m-20260804102639` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-mysql-stress-128-30m-20260804102639/report.md
3. **tidb** — `sysbench-tidb-stress-128-30m-20260804105602` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-tidb-stress-128-30m-20260804105602/report.md
4. **kaiwudb** — `sysbench-kaiwudb-stress-128-30m-20260804123053` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-kaiwudb-stress-128-30m-20260804123053/report.md
5. **oceanbase** — `sysbench-oceanbase-stress-128-30m-20260804130104` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-oceanbase-stress-128-30m-20260804130104/report.md
6. **cockroachdb** — `sysbench-cockroachdb-stress-128-30m-20260804133051` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-cockroachdb-stress-128-30m-20260804133051/report.md
7. **yugabyte** — `sysbench-yugabyte-stress-128-30m-20260804150423` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/sysbench-yugabyte-stress-128-30m-20260804150423/report.md
