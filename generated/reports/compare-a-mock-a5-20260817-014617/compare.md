# 跨库性能对比报告

- **生成时间**：2026-08-17 09:46:17 +0800
- **样本数**：7

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 压测场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 TPS | 平均 TPS | 峰值 tpmC | 平均 tpmC | 平均 SQL ops/s | 峰值 SQL ops/s | SELECT/INSERT/UPDATE/DELETE avg | 语句延迟 Max avg/peak ms | 语句条数 | RTO | RPO(行) | 校验 | 故障类型 | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Yugabyte | YugabyteDB | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 8 | 10.110.105.75:5433, 10.110.105.76:5433, 10.110.105.77:5433 | 679 ms（跳过灌数，仅检查已有 schema） | 4 表 × 1000 行/表 ≈ 4,000 行（schema 灌数） | — | — | — | 1.0 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（TPS 51.3） | [report.html](/data/fyx/benchmark/generated/reports/sysbench-yugabyte-stress-mock-1m-20260817013633/report.html) |
| PostgreSQL | PostgreSQL | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 8 | 10.110.105.75:5432 | 1.8 s（跳过灌数，仅检查已有 schema） | 4 表 × 1000 行/表 ≈ 4,000 行（schema 灌数） | — | — | — | 1.0 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（TPS 56507.3） | [report.html](/data/fyx/benchmark/generated/reports/sysbench-postgresql-stress-mock-1m-20260817013755/report.html) |
| MySQL | MySQL | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 8 | 10.110.105.75:3306 | 205 ms（跳过灌数，仅检查已有 schema） | 4 表 × 1000 行/表 ≈ 4,000 行（schema 灌数） | — | — | — | 1.0 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（TPS 38428.5） | [report.html](/data/fyx/benchmark/generated/reports/sysbench-mysql-stress-mock-1m-20260817013918/report.html) |
| TiDB | TiDB | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 8 | 10.110.105.75:4000, 10.110.105.76:4000, 10.110.105.77:4000 | 341 ms（跳过灌数，仅检查已有 schema） | 4 表 × 1000 行/表 ≈ 4,000 行（schema 灌数） | — | — | — | 1.0 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（TPS 5597.7） | [report.html](/data/fyx/benchmark/generated/reports/sysbench-tidb-stress-mock-1m-20260817014040/report.html) |
| OceanBase | OceanBase | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 8 | 10.110.105.75:2881, 10.110.105.76:2881, 10.110.105.77:2881 | 1.4 s（跳过灌数，仅检查已有 schema） | 4 表 × 1000 行/表 ≈ 4,000 行（schema 灌数） | — | — | — | 1.0 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（TPS 12899.5） | [report.html](/data/fyx/benchmark/generated/reports/sysbench-oceanbase-stress-mock-1m-20260817014202/report.html) |
| CockroachDB | CockroachDB | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 8 | 10.110.105.75:26367, 10.110.105.76:26368, 10.110.105.77:26369 | 1.7 s（跳过灌数，仅检查已有 schema） | 4 表 × 1000 行/表 ≈ 4,000 行（schema 灌数） | — | — | — | 1.0 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（TPS 5217.2） | [report.html](/data/fyx/benchmark/generated/reports/sysbench-cockroachdb-stress-mock-1m-20260817014324/report.html) |
| KaiwuDB | KaiwuDB | Sysbench OLTP（mixed OLTP） · 压力 | 压力测试（不限速，测极限吞吐） | 8 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | 10.5 s（跳过灌数） | 4 表 × 1000 行/表 ≈ 4,000 行（schema 灌数） | — | — | — | 1.0 | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（TPS 3568.1） | [report.html](/data/fyx/benchmark/generated/reports/sysbench-kaiwudb-stress-mock-1m-20260817014448/report.html) |

## 说明

- **峰值 / 平均 TPS**：压力报告取窗口 max/avg；稳态/HA 报告若无窗口则回退到 RTO 基线。
- **峰值 / 平均 tpmC**：TPC-C 的 New-Order/分钟（≡ NOPM）；无 TPC-C 数据时为 —。
- **SQL ops / 延迟**：来自单库 `driver_sql.json`（或报告内发压端 SQL 指标表）；mixed OLTP 时常 SQL ops > TPS。
- **语句条数**：来自单库 `statements.json`（发压端 JDBC 归一化语句）；无 sidecar 时为 0。
- **初始化**：PREPARING 墙钟时长。若标注「跳过灌数」表示库中已有 schema，本次未重新灌数（短耗时是检查开销，不是装数时间）。「含建表/灌数」才是真实装数。

## 主机资源使用对比（压测窗口）

| 库 / 标签 | 采集主机数 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- | --- |
| Yugabyte | 0 | — / — | — / — | — | — |
| PostgreSQL | 0 | — / — | — / — | — | — |
| MySQL | 0 | — / — | — / — | — | — |
| TiDB | 0 | — / — | — / — | — | — |
| OceanBase | 0 | — / — | — / — | — | — |
| CockroachDB | 0 | — / — | — / — | — | — |
| KaiwuDB | 0 | — / — | — / — | — | — |

CPU/内存/磁盘 IO 来自各单库 `host_metrics/*/metrics.csv`（跨主机样本合并后的 avg/max）。

## 数据目录占用对比

| 库 / 标签 | 初始目录 | 结束目录 | 目录增长 | 写入 IO（累计） | 压缩比 |
| --- | --- | --- | --- | --- | --- |
| Yugabyte | — | — | — | — | — |
| PostgreSQL | — | — | — | — | — |
| MySQL | — | — | — | — | — |
| TiDB | — | — | — | — | — |
| OceanBase | — | — | — | — | — |
| CockroachDB | — | — | — | — | — |
| KaiwuDB | — | — | — | — | — |

目录占用来自 `datadir_size.json`；mixed OLTP 不计算压缩比。写入 IO 为压测窗口磁盘写字节累计（有主机指标时）。

### OceanBase clog 说明

`clog` 是 redo/提交日志（类似 WAL），部署时 **预分配** 可达数百 GB/节点，不是业务数据。本批 ※ 为整树 `du`（含 clog），体积虚高；正式对比只看 `data/sstable` + `data/slog`。

## 语句统计（各库 Top by 平均延迟）

各输入目录均无 `statements.json`（或为空）。请确认实验结束时 UI 已保留 `/api/driver/statements`，且单库 `generate_ha_report.py` 写出了 sidecar。

## 单库报告索引

1. **Yugabyte** — `sysbench-yugabyte-stress-mock-1m-20260817013633` — /data/fyx/benchmark/generated/reports/sysbench-yugabyte-stress-mock-1m-20260817013633/report.md
2. **PostgreSQL** — `sysbench-postgresql-stress-mock-1m-20260817013755` — /data/fyx/benchmark/generated/reports/sysbench-postgresql-stress-mock-1m-20260817013755/report.md
3. **MySQL** — `sysbench-mysql-stress-mock-1m-20260817013918` — /data/fyx/benchmark/generated/reports/sysbench-mysql-stress-mock-1m-20260817013918/report.md
4. **TiDB** — `sysbench-tidb-stress-mock-1m-20260817014040` — /data/fyx/benchmark/generated/reports/sysbench-tidb-stress-mock-1m-20260817014040/report.md
5. **OceanBase** — `sysbench-oceanbase-stress-mock-1m-20260817014202` — /data/fyx/benchmark/generated/reports/sysbench-oceanbase-stress-mock-1m-20260817014202/report.md
6. **CockroachDB** — `sysbench-cockroachdb-stress-mock-1m-20260817014324` — /data/fyx/benchmark/generated/reports/sysbench-cockroachdb-stress-mock-1m-20260817014324/report.md
7. **KaiwuDB** — `sysbench-kaiwudb-stress-mock-1m-20260817014448` — /data/fyx/benchmark/generated/reports/sysbench-kaiwudb-stress-mock-1m-20260817014448/report.md
