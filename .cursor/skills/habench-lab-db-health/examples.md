# Examples

## Full self-check before a 7-DB suite

```bash
cd /home/blackhole/project/go/src/github.com/habench
./scripts/lab/check-7db-lab.sh --process --cluster
```

Expected: summary `fail=0`. Then start e.g. `./scripts/lab/manual-run-7db-sysbench-1h.sh`.

## Bench evaluation preflight (flow steps 1/4)

```bash
# connectivity + data_paths + SSH metrics + disk + caps
./scripts/lab/check-bench-preflight.sh --base

# A4: require cgroup attach
./scripts/lab/check-bench-preflight.sh --base --profile large-16c64g --strict-cgroup
```

Expected: `fail=0`（允许 WARN）。FAIL → 禁止进入 Ax。

## Only KaiwuDB after a node kill/recover

```bash
./scripts/lab/check-7db-lab.sh --db kaiwudb --process
```

## Agent reply template

```
75/76/77 实验室库自检（YYYY-MM-DD HH:MM +0800）

| 库 | 结果 |
|----|------|
| PostgreSQL | OK (75:5432) |
| MySQL | OK (75:3306) |
| TiDB | OK (3/3 SQL + PD 3/3 Up) |
| KaiwuDB | OK |
| OceanBase | OK |
| CockroachDB | OK |
| Yugabyte | OK |
| SSH :2233 | OK |

summary: ok=N fail=0 skip=0
```
