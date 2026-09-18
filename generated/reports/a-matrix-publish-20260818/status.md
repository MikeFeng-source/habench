# HABenchmark 矩阵 A 测试进度 · 2026-08-19

- **生成时间**：2026-08-19（更新：CRDB License / YB 稳定性说明）
- **Lab**：10.110.105.75 / 76 / 77（SSH :2233）
- **矩阵**：A1→A5 正式批跑（TPC-C wh10/50/100 + sysbench 64t · 各 1h）
- **发布站点**：[dbench.cn](https://dbench.cn)（HABenchmark 证据链）

---

## 1. 总体进度

| 套件 | 内容 | 任务数 | 已完成 | 状态 | 备注 |
|------|------|--------|--------|------|------|
| **A1** | PG + MySQL · TPC-C wh10 · 1h | 2 | **2** | ✅ 完成 | 2026-08-17 批跑 |
| **A2** | 7 库 · TPC-C wh10 · 1h | 7 | **5** | ⚠️ 中断 | 缺 CRDB、Yugabyte |
| **A3** | PG/MySQL/TiDB · wh50+wh100 | 6 | 0 | ❌ 未开始 | |
| **A4** | PG/TiDB/OB · wh100 | 3 | 0 | ❌ 未开始 | |
| **A5** | 7 库 · sysbench 64t · 1h | 7 | 0 | ❌ 未开始 | |
| **合计** | | **25** | **7** | **28%** | 全量未结束 |

**冒烟（mock ~1min）**：2026-08-17 A2/A5 七库连通 + 报告流水线 **fails=0**（非正式性能数据）。

---

## 2. A1 明细（2026-08-17）

| 库 | 实验 ID | 状态 | 报告（server75） |
|----|---------|------|------------------|
| PostgreSQL | `tpcc-postgresql-wh10-stress-1h-20260817015740` | OK | `generated/reports/tpcc-postgresql-wh10-stress-1h-20260817015740/` |
| MySQL | `tpcc-mysql-wh10-stress-1h-20260817025758` | OK | `generated/reports/tpcc-mysql-wh10-stress-1h-20260817025758/` |

- Compare：`generated/reports/compare-a-a1-20260817-035731/`（在 server75）
- 批目录：`generated/batch/a-a1-20260817-015738/` · `failures=0`

---

## 3. A2 明细（2026-08-17）

| # | 库 | 实验 ID | 状态 | 说明 |
|---|-----|---------|------|------|
| 1 | PostgreSQL | `…20260817035745` | OK | |
| 2 | MySQL | `…20260817045719` | OK | |
| 3 | TiDB | `…20260817055655` | OK | |
| 4 | KaiwuDB | `…20260817065629` | OK | |
| 5 | OceanBase | `…20260817075608` | OK | |
| 6 | **CockroachDB** | — | **BLOCKED** | CRDB **25.x 试用期结束**，无 License 时并发事务受限 |
| 7 | **Yugabyte** | — | **未跑 / 高风险** | Lab 上 **经常性宕机**，需集群恢复后再测 |

- 批目录：`generated/batch/a-a2-20260817-035743/` · 无 `SUMMARY.txt`（套件未结束）

### CockroachDB 阻塞根因（Lab 说明 · 2026-08-19）

Lab 部署 **CockroachDB 25.x**。官方策略：**试用期过后须安装 Enterprise License**，否则集群对**并发打开的事务数**有硬限制。

正式 A2 配置 `sutThreads=40`（TPC-C wh10 stress），preflight / 发压阶段即可能触发：

```text
ERROR: No license installed. The maximum number of concurrently open transactions has been reached.
  建议：Obtain and install a valid license to continue.
```

（走 PG 协议，日志里表现为 `PSQLException`，属 **CRDB 服务端** 返回，非 HABenchmark 问题。）

**可选处理：**

| 方案 | 说明 |
|------|------|
| **安装 CRDB License**（推荐，正式矩阵） | 向 Cockroach Labs 申请并 `cockroach license set`；装好后用原 YAML 重跑 |
| **降并发 workaround** | 临时将 `props.cockroachdb.wh10.stress` 中 `sutThreads` 降至 License 允许范围（如 8）；**不可与其他库 40 线程横向比** |
| **矩阵标注** | dbench 发布时在 compare 表注明「CRDB：无 License / 受限」，或暂从 A2 七库对比中剔除 |

**运维自检：**

```bash
psql "postgresql://root@10.110.105.75:26367/defaultdb?sslmode=disable" -c "SELECT version();"
# 集群未起时：bash /data/fyx/cockroachdb/start.sh（各节点）
```

### Yugabyte 环境风险（Lab 说明 · 2026-08-19）

Yugabyte 在本 Lab **经常性死机**（进程退出 / YSQL Not Ready / 需 recover），属于**环境稳定性问题**，不是单次压测脚本错误。

**发压前建议：**

```bash
# 三节点 YSQL 探测（用户 fengyouxu 启集群，勿 root 启）
ysqlsh -h 10.110.105.75 -p 5433 -U yugabyte -c 'select version();'
bash /data/fyx/habenchmark/yugabyte-recover.sh   # 异常时
```

若集群无法稳定维持 1h，A2/A5 的 Yugabyte 项应标记为 **SKIP（环境）**，勿与五库结果混为「七库完整矩阵」。

---

## 4. 已知问题

| 问题 | 影响 | 处理 |
|------|------|------|
| **CRDB 25.x 无 License** | A2/A5 CRDB 正式 40 线程无法跑满 | 安装 License，或降 `sutThreads` + 报告注明 |
| **Yugabyte 不稳定** | A2/A5 YB 易中断、难完成 1h | recover 后重试；长期需运维排障或矩阵 SKIP |
| SSH 端口 22 vs 2233 | host metrics / collect-hw 失败 | 已修 YAML + `HAB_SSH_PORT=2233` |
| KaiwuDB License（26267） | 高并发时单独受限 | 与 CRDB 不同端口；A2 8/17 KaiwuDB TPC-C 曾 OK |
| 8/17 正式报告未同步到本机 | 本地无法生成正式 compare | `./scripts/publish-a-matrix-status.sh --formal-aug17` |

---

## 5. 本地已生成的对比报告（dbench 证据链）

> **注意**：以下 compare 使用 **8/13–8/14 历史单库报告** 作性能参考；**正式 8/17 批跑 compare 需在 server75 同步报告后重新生成**。

| 报告 | 路径 | 用途 |
|------|------|------|
| A1 参考对比 | [`compare-a-a1-reference/`](./compare-a-a1-reference/compare.html) | PG + MySQL · tpmC 横向 |
| A2 部分对比（5 库） | [`compare-a-a2-partial-reference/`](./compare-a-a2-partial-reference/compare.html) | 缺 CRDB/YB |
| 发布索引 | [`status.html`](./status.html) | dbench.cn 风格总览 |

各 compare 目录含：`compare.html` · `compare.md` · `compare.json` · `evidence_bundle.json`（dbench / dbaMode 摄取）。

---

## 6. 刷新正式 8/17 发布包（server75）

```bash
cd /data/fyx/benchmark
git pull
export HAB_SSH_PORT=2233

# 同步 8/17 单库报告到本机（在 desktop 执行 rsync 拉取）
# rsync -av root@10.110.105.75:/data/fyx/benchmark/generated/reports/*20260817* ./generated/reports/

# 或在 server75 直接生成正式 compare
./scripts/publish-a-matrix-status.sh --formal-aug17
```

---

## 7. 发布 dbench.cn 检查清单

- [ ] 单库 `report.html` + `evidence.json` 齐全
- [ ] Compare `compare.json` + `evidence_bundle.json` 齐全
- [ ] 报告注明 **压力测试 / 非 HA**、**wh=10 / sutThreads=40**
- [ ] **CRDB**：注明 License 状态（25.x 试用过期 / 已安装 / 降并发 workaround）
- [ ] **Yugabyte**：注明集群是否稳定完成；若 SKIP 写清「Lab 环境宕机」
- [ ] 未完成的 A2/A3–A5 **不得**作为「七库完整矩阵」最终结论
- [ ] 可先发 **A2 五库 + A1 两库** 部分 compare，CRDB/YB 单独附录

---

*Generator: HABenchmark · Matrix A status · dbench.cn*
