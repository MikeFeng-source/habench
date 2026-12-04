# 示例

## KaiwuDB 三节点（当前实验室）

在仓库根目录：

```bash
python3 .cursor/skills/habench-ha-report/scripts/generate_ha_report.py \
  --ui-url 'http://127.0.0.1:8080/#/experiment' \
  --experiment-yaml generated/experiment-sysbench-kaiwudb-ha-10m.yaml \
  --collect-hw \
  --kwbase-home /data/fyx/kaiwudb
```

产出：

- `generated/reports/<id>/report.html`（推荐看图）
- `generated/reports/<id>/report.md`
- `generated/reports/<id>/tps.png`
