# Lab database start scripts (cgroup entry)

Each script wraps the native start command via `scripts/cgroup/db-start.sh`.
**Default: unlimited** (no cgroup cap). Enable with `HAB_CGROUP_PROFILE=...`.

| Script | Deploy target (suggested) |
|--------|---------------------------|
| `kaiwudb-start.sh` | `/data/fyx/kaiwudb/start.sh` |
| `tidb-start.sh` | invoke from recover / tiup helper |
| `postgresql-start.sh` | `/data/fyx/habench/lab-start/postgresql-start.sh` |
| `mysql-start.sh` | same pattern |
| `oceanbase-start.sh` | replace manual observer/cluster start |
| `tdengine-start.sh` | TD ops helper |
| `cockroachdb-start.sh` | `/data/fyx/cockroachdb/start.sh` |
| `yugabyte-start.sh` | via `yugabyte-recover.sh` |

Install cgroup tools first: `../cgroup/install-to-lab.sh`
