---
name: habench-lab-db-health
description: >-
  Verify lab database services on 10.110.105.75/76/77 (PostgreSQL, MySQL,
  TiDB, KaiwuDB, OceanBase, CockroachDB, Yugabyte): TCP/SQL/SSH/process/cluster
  self-check, plus bench evaluation preflight (data_paths, cgroup, connections,
  disk, license hints). Use when the user asks for 实验室数据库状态, 75/76/77
  服务检查, 7 库连通性, preflight, 测评前置检查, or lab DB health verification.
---

# habench 实验室 7 库自检 + 测评前置检查

对 `10.110.105.75` / `.76` / `.77` 上的对比压测数据库做连通与进程自检；正式开跑前再用 **bench preflight** 核对流图步骤 1/4（不含 2a 重装）。

## Agent 规则

1. **必须在宿主机网络命名空间执行**（Cursor Agent 沙箱进不了 `10.110.105.x`）。用 Shell 时请求 `all`（或等价禁用沙箱）权限。
2. 连通自检：`scripts/lab/check-7db-lab.sh`（skill 副本：本目录 `scripts/check-7db-lab.sh`）。
3. **测评 / 正式 Ax 前置**：优先  
   `./scripts/lab/check-bench-preflight.sh --base`  
   （可选 `--profile medium-8c32g|large-16c64g`、`--strict-cgroup`）。  
   规范说明：仓库 `docs/lab-bench-preflight.md`。
4. 用户说「确认状态 / 自检」→ `--process --cluster`；说「测评前置 / preflight / 能否开跑」→ **bench-preflight --base**。
5. 不要把 `check-5db-distributed.sh` 当成全集——它**不含** 75 上的 PostgreSQL / MySQL。

## 拓扑速查

| 库 | 布局 | 端口 |
|----|------|------|
| PostgreSQL | 仅 75 | `5432`（user/pass: `postgres`/`postgres`） |
| MySQL | 仅 75 | `3306`（`root`/`root`） |
| TiDB | 75/76/77 | SQL `4000`；PD `2379`；TiKV `20160` |
| KaiwuDB | 75/76/77 | `26267` / `26268` / `26269` |
| OceanBase | 75/76/77 | `2881`（`root@sys` / 见脚本默认） |
| CockroachDB | 75/76/77 | `26367` / `26368` / `26369` |
| Yugabyte | 75/76/77 | YSQL `5433`（`yugabyte`/`yugabyte`） |

SSH：`root@host` 端口 **`2233`**（`HAB_SSH_PORT` / `SSH_PORT`）。

## 执行

```bash
# 仅连通 + SQL + SSH
./scripts/lab/check-7db-lab.sh

# 完整自检（含进程 + TiDB PD stores）
./scripts/lab/check-7db-lab.sh --process --cluster

# 测评前置（推荐开跑前）
./scripts/lab/check-bench-preflight.sh --base
./scripts/lab/check-bench-preflight.sh --base --profile large-16c64g --strict-cgroup

# 子集
./scripts/lab/check-7db-lab.sh --db kaiwudb,tidb --process
./scripts/lab/check-bench-preflight.sh --db oceanbase,cockroachdb --base
```

退出码：`0` = 无 FAIL；任一 `FAIL` → `1`（WARN 不导致失败，除非 `--strict-cgroup` 等抬级）。

## 汇报格式

用简表，按库一行（或按检查类别），标明 **OK / FAIL / WARN**；末尾给 `ok/fail/warn/skip` 计数。FAIL 时附端口或路径，不要贴整段 `ss`/`ps`。

## 附加资源

- 端口 / 进程 / 凭证细节：[reference.md](reference.md)
- 命令示例：[examples.md](examples.md)
- 测评前置说明：仓库 `docs/lab-bench-preflight.md`
- 旧版仅 5 分布式库：`scripts/lab/check-5db-distributed.sh`
