# A1–A5 MOCK 冒烟

**默认快速模式（不灌数、不发压）**，只验证：YAML/props、TCP/SQL 连通、报告/compare 管线。

| 模式 | 命令 | 做什么 |
|------|------|--------|
| **quick（默认）** | `./scripts/lab/run-a-suite-mock.sh --suite all` | 连通 + 静态检查 + 合成报告/compare |
| quick 仅静态 | `... --dry-run` | 跳过 TCP/SQL，仍跑报告管线检查 |
| **load（可选）** | `... --mode load` | ~1min `runExperiment`；mock 关闭 collectHw/hostMetrics（正式套件再开） |

正式成绩仍用 1h 套件，不要用 mock 数字。

## 完整 1min 冒烟（发压 + 报告 + compare）

正式批跑前验证整条链路（含 cgroup）：

```bash
./scripts/sync-run-scripts.sh              # target/run/runExperiment.sh（Java11 + SSH 2233）
./scripts/sync-ha-report.sh
apt-get install -y python3-matplotlib      # 可选：report_tps.png
./scripts/lab/run-a-matrix-smoke.sh --no-ui    # 7×TPC-C + 7×sysbench，各 ~1min
./scripts/lab/run-a-matrix-smoke.sh --tpcc-only --no-ui
./scripts/lab/run-a-matrix-smoke.sh --no-cgroup --no-ui   # 跳过 cgroup
```

等价于 `run-a-matrix-all.sh --apply-cgroup` + `run-a-suite-mock.sh --mode load --suite a2/a5`。

**Yugabyte 易在批次末尾 DDL 超时**：mock 已把 Yugabyte 调到 a2/a5 第一个 job；若仍失败，先检查集群再单跑：

```bash
ysqlsh -h 10.110.105.75 -p 5433 -U yugabyte -c 'select 1'
./scripts/lab/run-a-suite-mock.sh --mode load --suite a5 --no-ui  # Yugabyte 排第一
```

```bash
./scripts/lab/run-a-suite-mock.sh --suite all
# 等价
python3 scripts/lab/a-suite-quick-check.py --suite all

./scripts/lab/run-a-suite-mock.sh --suite a1
./scripts/lab/a-suite-quick-check.py --suite a2 --tcp-only
```

## 配置

- `props.<db>.wh1.stress` — warehouses=1
- `tpcc-<db>-wh1-mock-1m.yaml` — `prepareSchema: true`（缺表/不完整时自动灌 wh1；已有完整数据则跳过）
