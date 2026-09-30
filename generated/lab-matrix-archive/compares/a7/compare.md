# 跨库性能对比报告

- **生成时间**：2026-09-29 15:10:57 +0800
- **样本数**：12
- **测试时间（样本）**：2026-09-28 07:00:47 +0800 ~ 2026-09-29 01:16:30 +0800

## 测试场景说明

本对照汇总 **同场景多库 TSBS 时序负载** 结果。各库「测试时间」可能略有先后（串行跑库），以表内时刻为准。

| 项 | 值 |
| --- | --- |
| 对照样本数 | 12 |
| 场景标签（去重） | TSBS 时序写入（cpu-only）· 压力 |
| 测试类型（去重） | 时序负载（TSBS；主指标 rows/s，非 OLTP 事务 TPS） |
| 测试时间（样本） | 2026-09-28 07:00:47 +0800 ~ 2026-09-29 01:16:30 +0800 |
| 主要看什么 | 主指标为 **TSBS 行吞吐 rows/s**（数据行/秒），**不是** OLTP 事务 TPS；SQL ops 因批量写常远小于 rows/s，勿与 Sysbench/TPC-C TPS 横比。 |

> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。

## 对比表

| 库 / 标签 | 数据库 | 测试时间 | 压测场景 | 类型 | 并发 | 端点 | 初始化时长 | 初始化数据量 | 峰值 rows/s（TSBS） | 平均 rows/s（TSBS） | 平均 tpmC（仅成功） | Overall tpmC | 失败数（驱动） | 失败率（驱动） | 平均 SQL ops/s | 峰值 SQL ops/s | SELECT/INSERT/UPDATE/DELETE avg | 语句延迟 Max avg/peak ms | 语句条数 | RTO | RPO(行) | 校验 | 故障类型 | 结论 | 单库报告 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| KaiwuDB-s1-w | KaiwuDB | 2026-09-28 07:00:47 +0800 | TSBS 时序写入（cpu-only）· 压力 | 时序负载（TSBS；主指标 rows/s，非 OLTP  | tsbs workers=10 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | — | scale=100 · 时间窗 2016-01-01T00:00:00Z → 2 | 18187.3 | 17634.1 | — | — | — | — | — | — | —/—/—/— | —/— | 0 | — | 0 | PASS | — | 通过（峰值 rows/s 18187.3，平均 rows/s 17634.1） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-kaiwudb-scenario-1-write-20260928065947/report.html) |
| KaiwuDB-s1-r | KaiwuDB | 2026-09-28 08:59:19 +0800 | TSBS 时序写入（cpu-only）· 压力 | 时序负载（TSBS；主指标 rows/s，非 OLTP  | tsbs workers=10 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | — | scale=100 · 时间窗 2016-01-01T00:00:00Z → 2 | 10587.3 | 9607.5 | — | — | — | — | — | — | —/—/—/— | —/— | 2 | — | 0 | PASS | — | 通过（峰值 rows/s 10587.3，平均 rows/s 9607.5） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-kaiwudb-scenario-1-read-20260928085819/report.html) |
| KaiwuDB-s2-w | KaiwuDB | 2026-09-28 09:20:54 +0800 | TSBS 时序写入（cpu-only）· 压力 | 时序负载（TSBS；主指标 rows/s，非 OLTP  | tsbs workers=10 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | — | scale=4000 · 时间窗 2016-01-01T00:00:00Z →  | 10458.2 | 10083.3 | — | — | — | — | — | — | —/—/—/— | —/— | 2 | — | 0 | PASS | — | 通过（峰值 rows/s 10458.2，平均 rows/s 10083.3） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-kaiwudb-scenario-2-write-20260928091954/report.html) |
| KaiwuDB-s2-r | KaiwuDB | 2026-09-28 09:43:40 +0800 | TSBS 时序写入（cpu-only）· 压力 | 时序负载（TSBS；主指标 rows/s，非 OLTP  | tsbs workers=10 | 10.110.105.75:26267, 10.110.105.76:26268, 10.110.105.77:26269 | — | scale=4000 · 时间窗 2016-01-01T00:00:00Z →  | 14953.6 | 14539.1 | — | — | — | — | — | — | —/—/—/— | —/— | 2 | — | 0 | PASS | — | 通过（峰值 rows/s 14953.6，平均 rows/s 14539.1） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-kaiwudb-scenario-2-read-20260928094240/report.html) |
| TDengine-s1-w | TDengine | 2026-09-28 10:06:36 +0800 | TSBS 时序写入（cpu-only）· 压力 | 时序负载（TSBS；主指标 rows/s，非 OLTP  | tsbs workers=10 | — | — | scale=100 · 时间窗 2016-01-01T00:00:00Z → 2 | 23550.5 | 23075.1 | — | — | — | — | — | — | —/—/—/— | —/— | 15 | — | 0 | PASS | — | 通过（峰值 rows/s 23550.5，平均 rows/s 23075.1） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-tdengine-scenario-1-write-20260928100536/report.html) |
| TDengine-s1-r | TDengine | 2026-09-28 10:28:12 +0800 | TSBS 时序写入（cpu-only）· 压力 | 时序负载（TSBS；主指标 rows/s，非 OLTP  | tsbs workers=10 | — | — | scale=100 · 时间窗 2016-01-01T00:00:00Z → 2 | 23814.3 | 23105.4 | — | — | — | — | — | — | —/—/—/— | —/— | 15 | — | 0 | PASS | — | 通过（峰值 rows/s 23814.3，平均 rows/s 23105.4） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-tdengine-scenario-1-read-20260928102712/report.html) |
| TDengine-s2-w | TDengine | 2026-09-28 10:49:44 +0800 | TSBS 时序写入（cpu-only）· 压力 | 时序负载（TSBS；主指标 rows/s，非 OLTP  | tsbs workers=10 | — | — | scale=4000 · 时间窗 2016-01-01T00:00:00Z →  | 23369.6 | 22976.5 | — | — | — | — | — | — | —/—/—/— | —/— | 15 | — | 0 | PASS | — | 通过（峰值 rows/s 23369.6，平均 rows/s 22976.5） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-tdengine-scenario-2-write-20260928104844/report.html) |
| TDengine-s2-r | TDengine | 2026-09-28 11:13:03 +0800 | TSBS 时序写入（cpu-only）· 压力 | 时序负载（TSBS；主指标 rows/s，非 OLTP  | tsbs workers=10 | — | — | scale=4000 · 时间窗 2016-01-01T00:00:00Z →  | 23795.2 | 23478.7 | — | — | — | — | — | — | —/—/—/— | —/— | 15 | — | 0 | PASS | — | 通过（峰值 rows/s 23795.2，平均 rows/s 23478.7） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-tdengine-scenario-2-read-20260928111203/report.html) |
| IoTDB-s1-w | IoTDB | 2026-09-29 00:09:31 +0800 | TSBS 时序写入（cpu-only）· 压力 | 时序负载（TSBS；主指标 rows/s，非 OLTP  | tsbs workers=10 | — | — | scale=100 · 时间窗 2016-01-01T00:00:00Z → 2 | 7255.0 | 6713.0 | — | — | — | — | — | — | —/—/—/— | —/— | 4 | — | 0 | PASS | — | 通过（峰值 rows/s 7255.0，平均 rows/s 6713.0） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-iotdb-scenario-1-write-20260929000831/report.html) |
| IoTDB-s1-r | IoTDB | 2026-09-29 00:31:12 +0800 | TSBS 时序写入（cpu-only）· 压力 | 时序负载（TSBS；主指标 rows/s，非 OLTP  | tsbs workers=10 | — | — | scale=100 · 时间窗 2016-01-01T00:00:00Z → 2 | 11221.4 | 8517.0 | — | — | — | — | — | — | —/—/—/— | —/— | 4 | — | 0 | PASS | — | 通过（峰值 rows/s 11221.4，平均 rows/s 8517.0） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-iotdb-scenario-1-read-20260929003012/report.html) |
| IoTDB-s2-w | IoTDB | 2026-09-29 00:52:43 +0800 | TSBS 时序写入（cpu-only）· 压力 | 时序负载（TSBS；主指标 rows/s，非 OLTP  | tsbs workers=10 | — | — | scale=4000 · 时间窗 2016-01-01T00:00:00Z →  | 10468.6 | 7235.6 | — | — | — | — | — | — | —/—/—/— | —/— | 4 | — | 0 | PASS | — | 通过（峰值 rows/s 10468.6，平均 rows/s 7235.6） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-iotdb-scenario-2-write-20260929005143/report.html) |
| IoTDB-s2-r | IoTDB | 2026-09-29 01:16:30 +0800 | TSBS 时序写入（cpu-only）· 压力 | 时序负载（TSBS；主指标 rows/s，非 OLTP  | tsbs workers=10 | — | — | scale=4000 · 时间窗 2016-01-01T00:00:00Z →  | 11000.0 | 7808.4 | — | — | — | — | — | — | —/—/—/— | —/— | 4 | — | 0 | PASS | — | 通过（峰值 rows/s 11000.0，平均 rows/s 7808.4） | [report.html](/home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-iotdb-scenario-2-read-20260929011530/report.html) |

## 说明

- **测试时间**：各库实验实际开始时刻（timeline / run_id），用于区分同场景不同批次；不是报告生成时间。
- **峰值 / 平均 rows/s**：TSBS 行吞吐（load mean rows/s 等）；**不是** OLTP 事务 TPS。
- **峰值 / 平均 tpmC**：TPC-C 的 New-Order/分钟（≡ NOPM）；无 TPC-C 数据时为 —。
- **SQL ops / 延迟**：JDBC 语句速率；TSBS 批量写时常 **SQL ops ≪ rows/s**，二者不可等价。
- **语句条数**：来自单库 `statements.json`（发压端 JDBC 归一化语句）；无 sidecar 时为 0。
- **初始化**：PREPARING 墙钟时长。若标注「跳过灌数」表示库中已有 schema，本次未重新灌数（短耗时是检查开销，不是装数时间）。「含建表/灌数」才是真实装数。

## 主机资源使用对比（压测窗口）

| 库 / 标签 | 采集主机数 | CPU avg/max % | 内存 avg/max % | 磁盘读 | 磁盘写 |
| --- | --- | --- | --- | --- | --- |
| KaiwuDB-s1-w | 0 | — / — | — / — | — | — |
| KaiwuDB-s1-r | 0 | — / — | — / — | — | — |
| KaiwuDB-s2-w | 0 | — / — | — / — | — | — |
| KaiwuDB-s2-r | 0 | — / — | — / — | — | — |
| TDengine-s1-w | 0 | — / — | — / — | — | — |
| TDengine-s1-r | 0 | — / — | — / — | — | — |
| TDengine-s2-w | 0 | — / — | — / — | — | — |
| TDengine-s2-r | 0 | — / — | — / — | — | — |
| IoTDB-s1-w | 0 | — / — | — / — | — | — |
| IoTDB-s1-r | 0 | — / — | — / — | — | — |
| IoTDB-s2-w | 0 | — / — | — / — | — | — |
| IoTDB-s2-r | 0 | — / — | — / — | — | — |

CPU/内存/磁盘 IO 来自各单库 `host_metrics/*/metrics.csv`（跨主机样本合并后的 avg/max）。

## 数据目录占用对比

| 库 / 标签 | 初始目录 | 结束目录 | 目录增长 | 写入 IO（累计） | 压缩比 |
| --- | --- | --- | --- | --- | --- |
| KaiwuDB-s1-w | — | — | — | — | — |
| KaiwuDB-s1-r | — | — | — | — | — |
| KaiwuDB-s2-w | — | — | — | — | — |
| KaiwuDB-s2-r | — | — | — | — | — |
| TDengine-s1-w | — | — | — | — | — |
| TDengine-s1-r | — | — | — | — | — |
| TDengine-s2-w | — | — | — | — | — |
| TDengine-s2-r | — | — | — | — | — |
| IoTDB-s1-w | — | — | — | — | — |
| IoTDB-s1-r | — | — | — | — | — |
| IoTDB-s2-w | — | — | — | — | — |
| IoTDB-s2-r | — | — | — | — | — |

目录占用来自 `datadir_size.json`；mixed OLTP 不计算压缩比。写入 IO 为压测窗口磁盘写字节累计（有主机指标时）。

## 语句统计（各库 Top by 平均延迟）

### KaiwuDB-s1-w（共 0 条）

无语句快照。

### KaiwuDB-s1-r（共 2 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 1 | 0 | — | 0.0 | `ALTER TABLE benchmark.cpu PARTITION BY HASHPOINT(PARTITION p0 VALUES FROM (?) TO (?), PARTITION p1 VALUES FROM (?) TO (?), PARTITION p2 VALUES FROM (?) TO (?))` |
| — | 67689 | 0 | — | 0.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usage_softirq1,usage_steal1,usage_guest1,us...` |

共 2 条归一化语句；上表展示延迟最高的 2 条。

### KaiwuDB-s2-w（共 2 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 1 | 0 | — | 0.0 | `ALTER TABLE benchmark.cpu PARTITION BY HASHPOINT(PARTITION p0 VALUES FROM (?) TO (?), PARTITION p1 VALUES FROM (?) TO (?), PARTITION p2 VALUES FROM (?) TO (?))` |
| — | 70158 | 0 | — | 0.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usage_softirq1,usage_steal1,usage_guest1,us...` |

共 2 条归一化语句；上表展示延迟最高的 2 条。

### KaiwuDB-s2-r（共 2 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 1 | 0 | — | 0.0 | `ALTER TABLE benchmark.cpu PARTITION BY HASHPOINT(PARTITION p0 VALUES FROM (?) TO (?), PARTITION p1 VALUES FROM (?) TO (?), PARTITION p2 VALUES FROM (?) TO (?))` |
| — | 100755 | 0 | — | 0.0 | `INSERT INTO benchmark.cpu (k_timestamp,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usage_softirq1,usage_steal1,usage_guest1,us...` |

共 2 条归一化语句；上表展示延迟最高的 2 条。

### TDengine-s1-w（共 15 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_4 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_1 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_5 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_9 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_0 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_3 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_7 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_2 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_6 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE DATABASE IF NOT EXISTS benchmark KEEP ? PRECISION ?` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_15 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_11 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_8 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_32 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_10 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?...` |

共 15 条归一化语句；上表展示延迟最高的 15 条。

### TDengine-s1-r（共 15 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_0 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE DATABASE IF NOT EXISTS benchmark KEEP ? PRECISION ?` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_1 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_5 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_9 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_4 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_8 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_3 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_7 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_2 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_6 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_11 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_40 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_35 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_44 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?...` |

共 15 条归一化语句；上表展示延迟最高的 15 条。

### TDengine-s2-w（共 15 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 346 | 0 | — | 0.0 | `INSERT INTO host_194 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?...` |
| — | 1 | 0 | — | 0.0 | `CREATE DATABASE IF NOT EXISTS benchmark KEEP ? PRECISION ?` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_1 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_4 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_6 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_0 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_2 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_9 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_5 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_7 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_3 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 346 | 0 | — | 0.0 | `INSERT INTO host_6 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?...` |
| — | 346 | 0 | — | 0.0 | `INSERT INTO host_1 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?...` |
| — | 346 | 0 | — | 0.0 | `INSERT INTO host_0 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?...` |
| — | 346 | 0 | — | 0.0 | `INSERT INTO host_2 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?...` |

共 15 条归一化语句；上表展示延迟最高的 15 条。

### TDengine-s2-r（共 15 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 1 | 0 | — | 0.0 | `CREATE DATABASE IF NOT EXISTS benchmark KEEP ? PRECISION ?` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_0 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_2 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_9 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_5 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_7 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_1 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS host_3 USING cpu (hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment) TAGS (?,?,?,?,?,?,?,?,...` |
| — | 346 | 0 | — | 0.0 | `INSERT INTO host_2 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?...` |
| — | 346 | 0 | — | 0.0 | `INSERT INTO host_8 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?...` |
| — | 346 | 0 | — | 0.0 | `INSERT INTO host_1 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?...` |
| — | 346 | 0 | — | 0.0 | `INSERT INTO host_0 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?...` |
| — | 346 | 0 | — | 0.0 | `INSERT INTO host_9 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?...` |
| — | 346 | 0 | — | 0.0 | `INSERT INTO host_4 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?...` |
| — | 346 | 0 | — | 0.0 | `INSERT INTO host_3 VALUES (?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?,?,?,?)(?,?,?,?,?,?,?,?...` |

共 15 条归一化语句；上表展示延迟最高的 15 条。

### IoTDB-s1-w（共 4 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 4457 | 0 | — | 0.0 | `INSERT INTO cpu(time,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usage_softirq1,usage_steal1,usage_guest1,usage_guest_nice1,ho...` |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS cpu (hostname STRING TAG, region STRING TAG, datacenter STRING TAG, rack STRING TAG, os STRING TAG, arch STRING TAG, team STRING T...` |
| — | 1 | 0 | — | 0.0 | `CREATE DATABASE IF NOT EXISTS benchmark` |
| — | 4459 | 0 | — | 0.0 | `USE benchmark` |

共 4 条归一化语句；上表展示延迟最高的 4 条。

### IoTDB-s1-r（共 4 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS cpu (hostname STRING TAG, region STRING TAG, datacenter STRING TAG, rack STRING TAG, os STRING TAG, arch STRING TAG, team STRING T...` |
| — | 5268 | 0 | — | 0.0 | `INSERT INTO cpu(time,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usage_softirq1,usage_steal1,usage_guest1,usage_guest_nice1,ho...` |
| — | 1 | 0 | — | 0.0 | `CREATE DATABASE IF NOT EXISTS benchmark` |
| — | 5270 | 0 | — | 0.0 | `USE benchmark` |

共 4 条归一化语句；上表展示延迟最高的 4 条。

### IoTDB-s2-w（共 4 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS cpu (hostname STRING TAG, region STRING TAG, datacenter STRING TAG, rack STRING TAG, os STRING TAG, arch STRING TAG, team STRING T...` |
| — | 4939 | 0 | — | 0.0 | `INSERT INTO cpu(time,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usage_softirq1,usage_steal1,usage_guest1,usage_guest_nice1,ho...` |
| — | 1 | 0 | — | 0.0 | `CREATE DATABASE IF NOT EXISTS benchmark` |
| — | 4941 | 0 | — | 0.0 | `USE benchmark` |

共 4 条归一化语句；上表展示延迟最高的 4 条。

### IoTDB-s2-r（共 4 条）

| 类型 | 成功次数 | 失败 | 平均延迟 ms | 平均行数 | SQL |
| --- | --- | --- | --- | --- | --- |
| — | 1 | 0 | — | 0.0 | `CREATE TABLE IF NOT EXISTS cpu (hostname STRING TAG, region STRING TAG, datacenter STRING TAG, rack STRING TAG, os STRING TAG, arch STRING TAG, team STRING T...` |
| — | 5155 | 0 | — | 0.0 | `INSERT INTO cpu(time,usage_user1,usage_system1,usage_idle1,usage_nice1,usage_iowait1,usage_irq1,usage_softirq1,usage_steal1,usage_guest1,usage_guest_nice1,ho...` |
| — | 1 | 0 | — | 0.0 | `CREATE DATABASE IF NOT EXISTS benchmark` |
| — | 5157 | 0 | — | 0.0 | `USE benchmark` |

共 4 条归一化语句；上表展示延迟最高的 4 条。

## 单库报告索引

1. **KaiwuDB-s1-w** — `tsbs-kaiwudb-scenario-1-write-20260928065947` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-kaiwudb-scenario-1-write-20260928065947/report.md
2. **KaiwuDB-s1-r** — `tsbs-kaiwudb-scenario-1-read-20260928085819` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-kaiwudb-scenario-1-read-20260928085819/report.md
3. **KaiwuDB-s2-w** — `tsbs-kaiwudb-scenario-2-write-20260928091954` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-kaiwudb-scenario-2-write-20260928091954/report.md
4. **KaiwuDB-s2-r** — `tsbs-kaiwudb-scenario-2-read-20260928094240` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-kaiwudb-scenario-2-read-20260928094240/report.md
5. **TDengine-s1-w** — `tsbs-tdengine-scenario-1-write-20260928100536` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-tdengine-scenario-1-write-20260928100536/report.md
6. **TDengine-s1-r** — `tsbs-tdengine-scenario-1-read-20260928102712` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-tdengine-scenario-1-read-20260928102712/report.md
7. **TDengine-s2-w** — `tsbs-tdengine-scenario-2-write-20260928104844` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-tdengine-scenario-2-write-20260928104844/report.md
8. **TDengine-s2-r** — `tsbs-tdengine-scenario-2-read-20260928111203` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-tdengine-scenario-2-read-20260928111203/report.md
9. **IoTDB-s1-w** — `tsbs-iotdb-scenario-1-write-20260929000831` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-iotdb-scenario-1-write-20260929000831/report.md
10. **IoTDB-s1-r** — `tsbs-iotdb-scenario-1-read-20260929003012` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-iotdb-scenario-1-read-20260929003012/report.md
11. **IoTDB-s2-w** — `tsbs-iotdb-scenario-2-write-20260929005143` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-iotdb-scenario-2-write-20260929005143/report.md
12. **IoTDB-s2-r** — `tsbs-iotdb-scenario-2-read-20260929011530` — /home/blackhole/project/go/src/github.com/habench/generated/lab-matrix-archive/reports-latest/tsbs-iotdb-scenario-2-read-20260929011530/report.md
