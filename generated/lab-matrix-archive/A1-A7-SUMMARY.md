# habench 实验室矩阵 A1–A7 测试情况汇总

**归档目录：** `generated/lab-matrix-archive/`  
**实验室：** 10.110.105.75 / 76 / 77（SSH `:2233`）  
**汇总时间：** 2026-09-29（A7 完成后）

## 总览

| Suite | 场景 | 规模 | 最新 batch | 结果 | Compare |
|-------|------|------|------------|------|---------|
| **A1** | TPC-C wh10 · 1h | PG / MySQL | 无独立 `a-a1-*` batch；见下方 wh10 报告 | 有历史报告（2026-08） | — |
| **A2** | TPC-C wh10 · 1h | 7 库 | 无独立 `a-a2-*` batch；wh10 报告散落 | 7 库均有历史报告 | — |
| **A3** | TPC-C wh50+wh100 · 1h | PG / MySQL / TiDB | `a-a3-resume-20260923-065729` | **6/6 OK** | [dbench.cn](https://dbench.cn) |
| **A4** | TPC-C wh100 · 1h | 7 库 | `a-a4-20260924-002931` | **4 OK / 1 FAIL**（OB）；CRDB/YB 未跑 | 无完整 compare |
| **A5** | sysbench stress · 64 线程 · 1h | 7 库 | `a-a5-20260924-074136` | **7/7 OK** | [dbench.cn](https://dbench.cn) |
| **A6** | sysbench stress · 64 线程 · 8h | 7 库 | `a-a6-20260924-162002` | **7/7 OK** | [dbench.cn](https://dbench.cn) |
| **A7** | TSBS scenario 1–2 · 写+读 | 4 时序库 × 4 = 16 | `a-a7-20260929-021545` | **16/16 OK** | [dbench.cn](https://dbench.cn) |

本仓库仅保留 `batches/{a3–a7}/` 与 YAML/props 快照；单实验报告与套件对比见 **dbench.cn**（`public/reports/`），勿再写入 `reports-latest/` / `compares/`。

---

## A1 — TPC-C wh10 · PostgreSQL / MySQL

| 项 | 说明 |
|----|------|
| 定义 | `run-a-suite.sh --suite a1`：2 job |
| 状态 | 实验室无 `a-a1-*` batch 目录；有早期单库报告 |
| 报告（75） | `tpcc-postgresql-wh10-stress-1h-20260813182333`、`tpcc-mysql-wh10-stress-1h-20260813192331` |

## A2 — TPC-C wh10 · 7 库

| 库 | 报告目录（75，时间戳） |
|----|------------------------|
| PostgreSQL | `…-20260813182333` |
| MySQL | `…-20260813192331` |
| TiDB | `…-20260813202330` |
| KaiwuDB | `…-20260814083901` |
| OceanBase | `…-20260814143156` |
| CockroachDB | `…-20260918092438` |
| Yugabyte | `…-20260918105838` |

无统一 suite SUMMARY；属矩阵早期 / gap 补跑产物。

## A3 — TPC-C wh50 + wh100 · PG / MySQL / TiDB

**Batch：** `a-a3-resume-20260923-065729` · **failures=0**

| Label | 状态 |
|-------|------|
| PostgreSQL-wh50 / MySQL-wh50 / TiDB-wh50 | OK |
| PostgreSQL-wh100 / MySQL-wh100 / TiDB-wh100 | OK |

Compare：`generated/reports/compare-a-a3-20260923-095438` → 本地 `compares/a3/`

## A4 — TPC-C wh100 · 7 库

**Batch：** `a-a4-20260924-002931`

| Label | 状态 | 备注 |
|-------|------|------|
| PostgreSQL / MySQL / TiDB / KaiwuDB | OK | |
| OceanBase | **FAIL** rc=1 | suite 在此中断（当时 CONTINUE 续跑不稳） |
| CockroachDB / Yugabyte | **未跑** | 受 OB 失败后 suite 停止影响 |

A5 中 OceanBase sysbench 已 OK，说明 OB 服务后续可用；A4 TPC-C wh100 需单独补跑 CRDB/YB（及可选重跑 OB）。

## A5 — sysbench · 64 threads · 1h · 7 库

**Batch：** `a-a5-20260924-074136` · **failures=0** · Compare：`compares/a5/`

PostgreSQL / MySQL / TiDB / KaiwuDB / OceanBase / CockroachDB / Yugabyte → 全部 OK。

## A6 — sysbench · 64 threads · 8h · 7 库

**Batch：** `a-a6-20260924-162002` · **failures=0** · Compare：`compares/a6/`

同上 7 库全部 OK（长稳）。

## A7 — TSBS scenario 1–2 · 写+读 · 4 时序库

**Batch：** `a-a7-20260929-021545` · **failures=0** · Compare：`compares/a7/`  
（resume 自多次中断：UiIngest OOM → IoTDB JDBC 1.3 → Influx token 空）

| DB | s1-w | s1-r | s2-w | s2-r |
|----|------|------|------|------|
| KaiwuDB | OK | OK | OK | OK |
| TDengine | OK | OK | OK | OK |
| IoTDB | OK | OK | OK | OK |
| InfluxDB | OK | OK | OK | OK |

场景定义：s1 = scale100 × 31 天；s2 = scale4000 × 4 天（见 `yaml-snapshot/tsbs-scenarios/`）。

过程问题与修复（已合入代码/实验室环境）：

1. UiIngest 语句指纹爆炸 → SQL 字面量归一化 + ingest 软失败 + `-Xmx4g`
2. IoTDB 实验室 classpath 仍为 JDBC 1.3 → 升级 2.0.11 + tsfile/service-rpc
3. Influx YAML `password` 空 → 从 `admin-token.txt` 自动灌入 token
4. suite `tee`+`pipefail` SIGPIPE 导致 FAIL 后不续跑 → trap PIPE / set +o pipefail

---

## 本地归档结构

```
generated/lab-matrix-archive/
  A1-A7-SUMMARY.md          ← 本文件
  DB-VERSIONS-AND-CONFIG.md ← 库版本与连接配置
  batches/{a3,a4,a5,a6,a7}/ ← results.tsv / SUMMARY / report-dirs
  compares/{a3,a5,a6,a7}/   ← compare.md/html/json + overlay
  reports-latest/<name>/    ← 单实验 report.md/html/evidence（拉取后）
  yaml-snapshot/            ← 关键实验 YAML / props（脱敏）
```

75 上权威路径仍为 `/data/fyx/habench/generated/{batch,reports}/`。
