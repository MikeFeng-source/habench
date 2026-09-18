# Generated profiles and lab fixtures

- **Commit:** example / fixture YAML under `generated/compare/` and selected
  `generated/experiment-*.yaml` used by docs and lab runners.
- **Do not commit:** run output under `generated/batch/`, `generated/reports/`,
  `generated/logs/`, and machine-local `generated/ha-node-bundle/` (gitignored;
  they inflate language stats with HTML/logs).

Regenerate experiment YAML with the project skill / script when parameters change:

```bash
python3 .cursor/skills/habench-generate-config/scripts/generate_experiment.py \
  --db kaiwudb --protocol pg \
  --endpoints 'host1:port,host2:port' \
  --duration 10m --scene sysbench --ha true \
  -o generated/experiment-sysbench-kaiwudb-ha-10m.yaml
```

Run from `target/run` after package:

```bash
./runExperiment.sh ../../generated/experiment-sysbench-kaiwudb-ha-10m.yaml
```

Lab matrix runners: `scripts/lab/` (see `scripts/lab/README.md`).
