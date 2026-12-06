# Lab 7-DB reference

## Hosts

| Host | Role |
|------|------|
| `10.110.105.75` | seed / single-node PG+MySQL + all distributed peers |
| `10.110.105.76` | distributed peer |
| `10.110.105.77` | distributed peer |

SSH: `root@<host> -p 2233`

## Endpoints

| DB | Endpoints | Protocol | Default auth |
|----|-----------|----------|--------------|
| PostgreSQL | `75:5432` | PG | `postgres` / `postgres` / db `postgres` |
| MySQL | `75:3306` | MySQL | `root` / `root` / db `test` |
| TiDB | `75/76/77:4000` | MySQL | `root` / empty / db `test` |
| KaiwuDB | `75:26267`, `76:26268`, `77:26269` | PG | `root` / empty / `defaultdb` |
| OceanBase | `75/76/77:2881` | MySQL | `root@sys` / `HAB_OB_PASSWORD`（config/lab.env） / `test` |
| CockroachDB | `75:26367`, `76:26368`, `77:26369` | PG | `root` / empty / `defaultdb` |
| Yugabyte | `75/76/77:5433` | PG | `yugabyte` / `yugabyte` / `yugabyte` |

Env overrides: `MYSQL_PASS`, `PG_PASS`, `OB_USER`, `OB_PASS`/`HAB_OB_PASSWORD`, `YB_PASS`, `SSH_PORT`. Prefer `config/lab.env` (gitignored).

## Expected processes (per host)

| Host | Processes |
|------|-----------|
| 75 | `mysqld`, lab `postgres` (`/data/fyx/postgres`), `tidb-server`, `pd-server`, `tikv-server`, `kwbase start`, `observer`, `cockroach start`, `yb-master`, `yb-tserver` |
| 76 / 77 | same distributed set **without** lab MySQL / lab PostgreSQL |

Note: OS-packaged PostgreSQL (14/16 on 75) may also run; lab stress uses `/data/fyx/postgres` on `:5432`.

## Cluster extras

- TiDB PD: `http://10.110.105.75:2379/pd/api/v1/stores` → expect **3/3 Up**
- KaiwuDB / Cockroach: per-node SQL `SELECT 1` is enough for preflight; deeper `node status` needs local `kwbase`/`cockroach` binary on a node

## Relation to other scripts

| Script | Scope |
|--------|-------|
| `scripts/lab/check-7db-lab.sh` | **Canonical** 7-DB + optional process/cluster |
| `scripts/lab/check-bench-preflight.sh` | **测评前置**：SSH 采集、`data_paths`/du、磁盘、cgroup、连接数/版本、OB 内存、CRDB license、Java 提示（可 `--base`） |
| `scripts/lab/check-5db-distributed.sh` | TiDB/KaiwuDB/OB/CRDB/YB only |
| `scripts/ha-node/check-yugabyte-cluster.sh` | Yugabyte-focused |
| `scripts/lab/manual-run-7db-sysbench-1h.sh --check-only` | TCP-only gate before long runs |

正式 Ax 前见仓库 `docs/lab-bench-preflight.md`。
