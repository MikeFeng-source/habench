# 五库 HA 模板闭环冒烟（P0-2 / node-process）

对应计划：`docs/TOOLING-CAPABILITY-ROADMAP.md` §0 / P0-2。

## 范围

| 库 | 模板 |
|----|------|
| kaiwudb | `sysbench-kaiwudb-ha-smoke-3m.yaml` |
| tidb | `sysbench-tidb-ha-smoke-3m.yaml` |
| oceanbase | `sysbench-oceanbase-ha-smoke-3m.yaml` |
| cockroachdb | `sysbench-cockroachdb-ha-smoke-3m.yaml` |
| yugabyte | `sysbench-yugabyte-ha-smoke-3m.yaml` |

- 场景：sysbench insert-only + accounting HA  
- 故障：`fault_type: node-process`（inject/recover 脚本）  
- 时长：3 分钟（仅 `--with-experiment` 时真正发压）  
- 硬约束：`databaseId` + `config/db-capabilities.yaml`（仅分布式）

> `network` 故障模板的闭环冒烟尚未纳入本目录；本套聚焦 **node-process** 全链路。

## 怎么跑

```bash
# 1) 仅静态检查（无 SSH / 不杀进程）— 秒级
./scripts/ha-node/smoke-ha-template-loop.sh --dry-run

# 2) 默认闭环：静态 + kill→recover 冒烟（需实验室 SSH / 已装 ha-node bundle）
./scripts/ha-node/smoke-ha-template-loop.sh
# 或单库：
./scripts/ha-node/smoke-ha-template-loop.sh --db tidb

# 3) 完整闭环：再加 3 分钟发压（需 mvn package；五库约 20+ 分钟）
./scripts/ha-node/smoke-ha-template-loop.sh --with-experiment
```

前置：

```bash
# 下发 inject/recover + node.env.*（若尚未安装）
python3 scripts/ha-node/install_bundle.py \
  --bundle generated/ha-node-bundle \
  --remote-dir /data/fyx/habenchmark \
  --ssh-user root --ssh-port 2233
```

## 闭环判定

| 阶段 | 通过标准 |
|------|----------|
| static | capabilities 允许 HA；YAML 含 `databaseId` / `fault_type: node-process` / inject+recover |
| kill | `verify-kill-recover`：杀进程后连失败，recover 后连成功 |
| experiment | `run-ha-experiment` 跑完 3m 模板，产生报告（RTO/RPO 字段可出） |

## 重新生成模板

```bash
# 见 scripts/ha-node/smoke-ha-template-loop.sh 同目录仓库根执行 generate_experiment
# 或直接改 endpoints 后重跑生成命令（habenchmark-generate-config）
```

实验室默认入口见各 YAML 头注释（`10.110.105.75/76/77`）。
