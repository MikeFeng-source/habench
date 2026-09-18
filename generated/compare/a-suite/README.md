# 矩阵 A1–A5 正式批跑

**一键入口（含 cgroup 资源限制 + 串行 A1→A5）：**

```bash
./scripts/lab/run-a-matrix-all.sh --install-cgroup --dry-run   # 预览安装
./scripts/lab/run-a-matrix-all.sh --install-only               # 安装 + setup，不跑压测
./scripts/lab/run-a-matrix-all.sh --from a3          # 从 A3 续跑
./scripts/lab/run-a-matrix-all.sh --apply-cgroup --suite a1   # 仅下发 cgroup 限制（不跑压测）
./scripts/lab/run-a-matrix-all.sh --verify-cgroup --suite a1  # 检查 A1 profile 是否生效
```

统一入口（发压 + 单库报告 + compare，不含 cgroup 自动应用）：

```bash
./scripts/lab/run-a-suite.sh --suite a1          # PG/MySQL TPC-C wh10 1h
./scripts/lab/run-a-suite.sh --suite a2          # 7 库 TPC-C wh10 1h
./scripts/lab/run-a-suite.sh --suite a3          # PG/MySQL/TiDB wh50+wh100 1h
./scripts/lab/run-a-suite.sh --suite a4          # PG/TiDB/OB wh100 1h
./scripts/lab/run-a-suite.sh --suite a5          # 7 库 sysbench 64 1h
./scripts/lab/run-a-suite.sh --suite all         # 串行 A1→A5（墙钟约数天）

./scripts/lab/run-a1.sh   # 等价 --suite a1
./scripts/lab/run-a-suite.sh --suite a2 --dry-run
./scripts/lab/run-a-suite.sh --suite a5 --compare-only
```

## 报告产物

| 类型 | 路径 |
|------|------|
| 单库报告 | `generated/reports/<experiment>-<ts>/report.md` `.html` `report_tps.png`（TPC-C 另有 tpmC 图） |
| 批日志 | `generated/batch/a-<suite>-<ts>/`（`results.tsv` `SUMMARY.txt`） |
| 横向 compare | `generated/reports/compare-a-<suite>-<ts>/compare.md` `.html` |

正式 YAML 已开 `collectHw` / `collectHostMetrics`。

**Cgroup profile（`run-a-matrix-all.sh` 自动按套件切换）：**

| 套件 | profile |
|------|---------|
| A1 | `small-4c16g` (4C+16G) |
| A2/A3/A5 | `medium-8c32g` (8C+32G) |
| A4 | `large-16c64g` (16C+64G) |

## 冒烟验证（正式批跑前）

| 阶段 | 命令 | 说明 |
|------|------|------|
| **Java 11+** | `./scripts/check-java.sh` | bytecode 55；lab 默认 Java 8 会报 UnsupportedClassVersionError |
| 报告脚本同步 | `./scripts/sync-ha-report.sh` | 将 `scripts/ha-report/` 同步到 `.cursor/skills/...`（Java 回退路径） |
| 启动脚本同步 | `./scripts/sync-run-scripts.sh` | 确保 `target/run/runExperiment.sh` 含 `HAB_SSH_PORT=2233` |
| 静态连通 | `./scripts/lab/run-a-suite-mock.sh --suite all` | 默认 quick：不发压，检查 YAML/连通/compare 脚本 |
| **完整 1min 冒烟** | `./scripts/lab/run-a-matrix-smoke.sh --no-ui` | cgroup + 7 库 TPC-C + 7 库 sysbench（各 ~1min），验证 report/compare |
| 仅 TPC-C / sysbench | `./scripts/lab/run-a-matrix-smoke.sh --tpcc-only` / `--sysbench-only` | 子集 |

`run-a-matrix-smoke.sh` 启动时会自动执行 `sync-ha-report.sh`（若 `.cursor` 副本缺失或 drift）；canonical 路径为 `scripts/ha-report/`。

## Lab 环境限制（2026-08 现网）

| 库 | 说明 | 对矩阵的影响 |
|----|------|--------------|
| **CockroachDB 25.x** | 试用期过后须 **Enterprise License**，否则并发打开事务数受限 | A2/A5 正式 `sutThreads=40` 可能 preflight 失败；需装 License 或降并发并在 dbench 注明 |
| **Yugabyte** | Lab 上 **经常性宕机**，需 `yugabyte-recover.sh` | 1h 正式跑前必须 YSQL 探测；不稳定时 A2/A5 标注 SKIP（环境） |

进度与 dbench 发布包：`generated/reports/a-matrix-publish-20260818/status.html`
