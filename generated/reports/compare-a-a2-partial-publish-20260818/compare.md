# 跨库性能对比报告

- **生成时间**：2026-08-18 14:51:06 +0800
- **样本数**：5

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 压测场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 TPS | 平均 TPS | 峰值 tpmC | 平均 tpmC | 平均 SQL ops/s | 峰值 SQL ops/s | SELECT/INSERT/UPDATE/DELETE avg | 语句延迟 Max avg/peak ms | 语句条数 | RTO | RPO(行) | 校验 | 故障类型 | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| PostgreSQL | PostgreSQL | TPC-C · 压力 · wh=10 | 压力测试（不限速，测极限吞吐） | sutThreads=40 | 10.110.105.75:5432 | 1.0 s（跳过灌数，仅检查已有 schema） | 10 仓（TPC-C warehouses） | 95.4 | 95.4 | 3060.0 | 2513.4 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（峰值 TPS 95.4，平均 TPS 95.4） | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-postgresql-wh10-stress-1h-20260813182333/report.html) |
| MySQL | MySQL | TPC-C · 压力 · wh=10 | 压力测试（不限速，测极限吞吐） | sutThreads=40 | 10.110.105.75:3306 | 1.9 s（跳过灌数，仅检查已有 schema） | 10 仓（TPC-C warehouses） | 82.3 | 82.3 | 2424.0 | 2185.1 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（峰值 TPS 82.3，平均 TPS 82.3） | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-mysql-wh10-stress-1h-20260813192331/report.html) |
| TiDB | TiDB | TPC-C · 压力 · wh=10 | 压力测试（不限速，测极限吞吐） | sutThreads=40 | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 | 83.41 min（含建表/灌数） | 10 仓（TPC-C warehouses） | — | — | 2748.0 | 2462.2 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过 | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-tidb-wh10-stress-1h-20260813202330/report.html) |
| KaiwuDB | KaiwuDB | TPC-C · 压力 · wh=10 | 压力测试（不限速，测极限吞吐） | sutThreads=40 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | 52.41 min（含建表/灌数） | 10 仓（TPC-C warehouses） | 73.5 | 73.5 | 2862.0 | 2220.2 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（峰值 TPS 73.5，平均 TPS 73.5） | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-kaiwudb-wh10-stress-1h-20260814083901/report.html) |
| OceanBase | OceanBase | TPC-C · 压力 · wh=10 | 压力测试（不限速，测极限吞吐） | sutThreads=40 | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 | 989 ms（跳过灌数，仅检查已有 schema） | 10 仓（TPC-C warehouses） | 83.6 | 83.6 | 2646.0 | 2090.2 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（峰值 TPS 83.6，平均 TPS 83.6） | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-oceanbase-wh10-stress-1h-20260814143156/report.html) |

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
| PostgreSQL | 0 | — / — | — / — | — | — |
| MySQL | 0 | — / — | — / — | — | — |
| TiDB | 0 | — / — | — / — | — | — |
| KaiwuDB | 0 | — / — | — / — | — | — |
| OceanBase | 0 | — / — | — / — | — | — |

CPU/内存/磁盘 IO 来自各单库 `host_metrics/*/metrics.csv`（跨主机样本合并后的 avg/max）。

## 数据目录占用对比

| 库 / 标签 | 初始目录 | 结束目录 | 目录增长 | 写入 IO（累计） | 压缩比 |
| --- | --- | --- | --- | --- | --- |
| PostgreSQL | 0 B | 0 B | 0 B | 0 B | 不适用（非纯 insert） |
| MySQL | 0 B | 0 B | 0 B | 0 B | 不适用（非纯 insert） |
| TiDB | 0 B | 0 B | 0 B | 0 B | 不适用（非纯 insert） |
| KaiwuDB | 0 B | 0 B | 0 B | 0 B | 不适用（非纯 insert） |
| OceanBase | 0 B | 0 B | 0 B | 0 B | 不适用（非纯 insert） |

目录占用来自 `datadir_size.json`；mixed OLTP 不计算压缩比。写入 IO 为压测窗口磁盘写字节累计（有主机指标时）。

### OceanBase clog 说明

`clog` 是 redo/提交日志（类似 WAL），部署时 **预分配** 可达数百 GB/节点，不是业务数据。本批 ※ 为整树 `du`（含 clog），体积虚高；正式对比只看 `data/sstable` + `data/slog`。

## 节点硬件配置（摘自各库报告）

### PostgreSQL

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | ?C | — | — |

### MySQL

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | ?C | — | — |

### TiDB

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | ?C | — | — |
| 10.110.105.76 | ?C | — | — |
| 10.110.105.77 | ?C | — | — |

### KaiwuDB

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | ?C | — | — |
| 10.110.105.76 | ?C | — | — |
| 10.110.105.77 | ?C | — | — |

### OceanBase

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | ?C | — | — |
| 10.110.105.76 | ?C | — | — |
| 10.110.105.77 | ?C | — | — |

## 语句统计（各库 Top by 平均延迟）

各输入目录均无 `statements.json`（或为空）。请确认实验结束时 UI 已保留 `/api/driver/statements`，且单库 `generate_ha_report.py` 写出了 sidecar。

## 单库报告索引

1. **PostgreSQL** — `tpcc-postgresql-wh10-stress-1h-20260813182333` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-postgresql-wh10-stress-1h-20260813182333/report.md
2. **MySQL** — `tpcc-mysql-wh10-stress-1h-20260813192331` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-mysql-wh10-stress-1h-20260813192331/report.md
3. **TiDB** — `tpcc-tidb-wh10-stress-1h-20260813202330` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-tidb-wh10-stress-1h-20260813202330/report.md
4. **KaiwuDB** — `tpcc-kaiwudb-wh10-stress-1h-20260814083901` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-kaiwudb-wh10-stress-1h-20260814083901/report.md
5. **OceanBase** — `tpcc-oceanbase-wh10-stress-1h-20260814143156` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-oceanbase-wh10-stress-1h-20260814143156/report.md
