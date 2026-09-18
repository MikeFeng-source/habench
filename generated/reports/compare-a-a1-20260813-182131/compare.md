# 跨库性能对比报告

- **生成时间**：2026-08-13 18:21:31 +0800
- **样本数**：2

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 压测场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 TPS | 平均 TPS | 峰值 tpmC | 平均 tpmC | 平均 SQL ops/s | 峰值 SQL ops/s | SELECT/INSERT/UPDATE/DELETE avg | 语句延迟 Max avg/peak ms | 语句条数 | RTO | RPO(行) | 校验 | 故障类型 | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| PostgreSQL | PostgreSQL | TPC-C · 压力 · wh=10 | 压力测试（不限速，测极限吞吐） | sutThreads=40 | 10.110.105.75:5432 | 604 ms（跳过灌数，仅检查已有 schema） | 10 仓（TPC-C warehouses） | 81.4 | 81.4 | 2502.0 | 1596.3 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（峰值 TPS 81.4，平均 TPS 81.4） | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-postgresql-wh10-stress-1h-20260813162135/report.html) |
| MySQL | MySQL | TPC-C · 压力 · wh=10 | 压力测试（不限速，测极限吞吐） | sutThreads=40 | 10.110.105.75:3306 | 1.8 s（跳过灌数，仅检查已有 schema） | 10 仓（TPC-C warehouses） | 85.3 | 85.3 | 2502.0 | 2086.3 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（峰值 TPS 85.3，平均 TPS 85.3） | [report.html](/home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-mysql-wh10-stress-1h-20260813172133/report.html) |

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

CPU/内存/磁盘 IO 来自各单库 `host_metrics/*/metrics.csv`（跨主机样本合并后的 avg/max）。

## 数据目录占用对比

| 库 / 标签 | 初始目录 | 结束目录 | 目录增长 | 写入 IO（累计） | 压缩比 |
| --- | --- | --- | --- | --- | --- |
| PostgreSQL | 0 B | 0 B | 0 B | 0 B | 不适用（非纯 insert） |
| MySQL | 0 B | 0 B | 0 B | 0 B | 不适用（非纯 insert） |

目录占用来自 `datadir_size.json`；mixed OLTP 不计算压缩比。写入 IO 为压测窗口磁盘写字节累计（有主机指标时）。

## 节点硬件配置（摘自各库报告）

### PostgreSQL

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | ?C | — | — |

### MySQL

| 主机 | CPU | 内存 | 磁盘（摘要） |
| --- | --- | --- | --- |
| 10.110.105.75 | ?C | — | — |

## 语句统计（各库 Top by 平均延迟）

各输入目录均无 `statements.json`（或为空）。请确认实验结束时 UI 已保留 `/api/driver/statements`，且单库 `generate_ha_report.py` 写出了 sidecar。

## 单库报告索引

1. **PostgreSQL** — `tpcc-postgresql-wh10-stress-1h-20260813162135` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-postgresql-wh10-stress-1h-20260813162135/report.md
2. **MySQL** — `tpcc-mysql-wh10-stress-1h-20260813172133` — /home/blackhole/project/go/src/github.com/benchmark/generated/reports/tpcc-mysql-wh10-stress-1h-20260813172133/report.md
