# HA node inject / recover scripts

Lab-specific paths live in a **per-db** `node.env.<db>` beside these scripts.
Experiment YAML only references script paths; scripts auto-load the matching env:

```text
tidb-recover.sh  →  node.env.tidb
kaiwudb-recover.sh → node.env.kaiwudb
```

Override with `HAB_NODE_ENV=/path/to/file` if needed.

```yaml
bladeTargets:
  - targetHost: 10.110.105.75
    injectCommand: bash /data/fyx/habench/<vendor>-inject.sh
    recoverCommand: bash /data/fyx/habench/<vendor>-recover.sh
```

All five vendors use `injectCommand` for **node-process** (TiDB: tidb+tikv; Yugabyte: yugabyted+tserver+master).

## Layout on each DB host

```text
/data/fyx/habench/
  _common.sh
  *-inject.sh / *-recover.sh
  node.env.kaiwudb | node.env.tidb | ...   # multi-db safe
  lab-start/          # optional: --with-lab-start
  cgroup/             # optional: --with-cgroup (default unlimited)
```

## HA 发压流程（推荐）

```bash
# 安装 → kill 冒烟 → 发压（冒烟失败则中止）
./scripts/ha-node/run-ha-experiment.sh --db tidb \
  --yaml generated/compare/sysbench-ha-2h/sysbench-tidb-ha-2h-q500.yaml

./generated/compare/sysbench-ha-2h/run-all.sh
```

单独冒烟：`./scripts/ha-node/verify-kill-recover.sh --db all`（约 5～15 分钟）

**P0-2 五库模板闭环冒烟**（静态 → kill/recover → 可选 3m 发压）：

```bash
./scripts/ha-node/smoke-ha-template-loop.sh --dry-run          # 仅检查 YAML/能力规则
./scripts/ha-node/smoke-ha-template-loop.sh                   # + kill/recover
./scripts/ha-node/smoke-ha-template-loop.sh --with-experiment # + 3m HA 短跑
```

套件目录：`generated/compare/sysbench-ha-smoke/`

SSH：脚本会在未设置 `SSH_AUTH_SOCK` 时自动使用 `/run/user/$UID/keyring/ssh`（gnome-keyring）。若仍 `Permission denied`，先确认 keyring 已解锁。

**迁移手册（安装·初始化·初始验证）**：[docs/ha-db-start-stop-migration.md](../../docs/ha-db-start-stop-migration.md)  
**完整运维手册**：[docs/lab-db-ops-runbook.md](../../docs/lab-db-ops-runbook.md)


## Generate + install

```bash
# Install all DBs' envs from generated/ha-node-bundle/<db>/<host>/
python3 scripts/ha-node/install_bundle.py \
  --bundle generated/ha-node-bundle \
  --remote-dir /data/fyx/habench \
  --ssh-user root --ssh-port 2233
# Optional: per-DB cgroup wrappers + limits (default unlimited)
#   --with-lab-start --with-cgroup
# 每台库机仅 1 次 SSH（tar 流式下发脚本 + 全部 node.env.<db>）

# Or one DB only
python3 scripts/ha-node/install_bundle.py \
  --bundle generated/ha-node-bundle/tidb \
  --ssh-port 2233
```

Installing `tidb` does **not** overwrite `node.env.kaiwudb`.

## Contract

Each script sources env via `_common.sh`:

1. `HAB_NODE_ENV` if set  
2. else `node.env.<db>` inferred from script name  
3. else legacy `node.env` (single-db hosts only)

Required keys are documented at the top of each script.
