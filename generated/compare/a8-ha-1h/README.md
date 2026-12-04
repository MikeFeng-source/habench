# A8 HA consistency · 1h

Distributed only · node-process kill · business RTO · insert/TSBS accounting RPO.

| Job | Workload |
|-----|----------|
| tsbs-iotdb/tdengine/kaiwudb-ha-1h | sustained TSBS (loopData) @ ~10k rows/s + HA |
| sysbench-kaiwudb-ha-1h-q500 | insert-only + HA |
| sysbench-oceanbase/tidb/cockroachdb/yugabyte-ha-1h-q500 | insert-only + HA |

```bash
python3 scripts/lab/generate_a8_ha_1h.py
./scripts/lab/run-a8.sh --dry-run
./scripts/lab/run-a8.sh
```
