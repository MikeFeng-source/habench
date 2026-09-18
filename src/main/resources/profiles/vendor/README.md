# Vendor / product-specific experiment profiles

Optional examples that target a particular database product or lab layout.
They are **not** the default path for habench.

| Profile | Notes |
|---------|-------|
| `experiment-tsbs-kaiwudb-*.yaml` | TSBS `target: kaiwudb2.0` + PG-wire cluster ports |
| `experiment-sysbench-kaiwudb-cluster-local.example.yaml` | Local multi-node `defaultdb` URLs |
| `experiment-sysbench-chaosblade-*.yaml` | ChaosBlade against lab hosts / local 3-node |
| `experiment-sysbench-smoke.yaml` / `write-200tps.yaml` | Lab smoke / sustain load |

Docker compose for KaiwuDB-style 3-node:

```bash
export SAMPLE_DOCKER_COMPOSE=deploy/docker/vendor/docker-compose.kaiwudb-3node.example.yml
export SAMPLE_DB_IMAGE=your/image:tag
export SAMPLE_DB_INIT_BINARY=./kwbase   # or ./db
./deploy/docker/startDockerCluster.sh
```

Prefer the neutral profiles under `profiles/` (PostgreSQL on `5432`) for new work.
