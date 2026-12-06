# cgroup2 per-database resource limits

OS-level **total** CPU/memory caps per database on each lab node. Default is **unlimited** (passthrough).

## Layout

```text
scripts/cgroup/
  _common.sh
  resolve_profile.py
  setup-cgroup2.sh      # one-time on each node (root)
  db-start.sh           # start command under limits
  db-reattach.sh        # attach already-running PIDs (systemd/tiup)
  limit-keeper.sh       # keep the stamped cap and pull new PIDs back in
  db-status.sh
  install-to-lab.sh     # deploy to 75/76/77

config/resource-profiles.yaml   # profiles + db_defaults (all unlimited)
```

Remote: `/data/fyx/habench/cgroup/`

## Quick start

```bash
# Deploy (when lab is idle)
./scripts/cgroup/install-to-lab.sh

# One-time on each node
ssh -p 2233 root@10.110.105.75 'bash /data/fyx/habench/cgroup/setup-cgroup2.sh'

# Enable limits for one run
export HAB_CGROUP_PROFILE=medium-16c32g
bash /data/fyx/habench/cgroup/db-start.sh kaiwudb -- /data/fyx/kaiwudb/start-inner.sh
```

## Enable limits

| Method | Example |
|--------|---------|
| Env (session) | `export HAB_CGROUP_PROFILE=medium-16c32g` |
| CLI | `db-start.sh kaiwudb --profile small-4c8g -- ...` |
| Config | Edit `db_defaults.kaiwudb` in `resource-profiles.yaml` |

`HAB_CGROUP_ENABLED=1` without profile → `medium-16c32g`.

A numeric apply writes a stamp under `/var/lib/habench/cgroup-active/<db>` and starts `limit-keeper.sh`, which rewrites `cpu.max` / `memory.max` and moves matching PIDs back into the leaf every few seconds. `db-reattach.sh` with no profile reapplies that stamp (HA recover). `--profile unlimited` stops the keeper and clears the cap.

## Lab start entrypoints

Use `scripts/lab-start/<db>.sh` (deploy or symlink on nodes). HA recover scripts call the same paths when `HAB_CGROUP_DIR` is present.

See [docs/lab-db-ops-runbook.md](../../docs/lab-db-ops-runbook.md) § cgroup.
