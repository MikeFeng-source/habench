# Generated experiment profiles

YAML here is produced by the `habenchmark-generate-config` skill / script.
Do not hand-edit as source of truth — regenerate when parameters change.

Example:

```bash
python3 ~/.cursor/skills/habenchmark-generate-config/scripts/generate_experiment.py \
  --db kaiwudb --protocol pg \
  --endpoints '10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269' \
  --duration 10m --scene sysbench --ha true \
  -o generated/experiment-sysbench-kaiwudb-ha-10m.yaml
```

Run from `target/run` after package:

```bash
./runExperiment.sh ../../generated/experiment-sysbench-kaiwudb-ha-10m.yaml
```
