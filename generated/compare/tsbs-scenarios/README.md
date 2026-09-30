# TSBS 四场景正式对比（时序库）— 矩阵 A7

来源：飞书 TSBS 性能测试说明 + `scripts/lab/generate_tsbs_scenarios.py`

| 场景 | scale | 时间窗 | A7 首轮 |
|------|-------|--------|---------|
| 1 | 100 | 31 天 | **正式** write + read |
| 2 | 4,000 | 4 天 | **正式** write + read |
| 3 | 100,000 | 3 小时 | 可选 / 缩小冒烟 |
| 4 | 1,000,000 | 3 分钟 | 可选（burst） |

**支持库：** KaiwuDB、TDengine、IoTDB、InfluxDB

**公共参数：** `cpu-only` · `columns=10` · `orderQuantity=10` · `insertType=insert` · `workers=10`

IoTDB：JDBC `?sql_dialect=table`（2.x 表模型）。

## 生成 YAML

```bash
python3 scripts/lab/generate_tsbs_scenarios.py
# 仅 A7 首轮：
python3 scripts/lab/generate_tsbs_scenarios.py --scenario 1 --scenario 2
```

产出：`tsbs-{db}-scenario-{1..4}-{write|read}.yaml`

## 跑 A7（正式）

```bash
./scripts/lab/run-a7.sh --dry-run
./scripts/lab/run-a7.sh
# 或
./scripts/lab/run-a-suite.sh --suite a7
```

单场景 / 单库（旧入口仍可用）：

```bash
./scripts/lab/run-tsbs-scenarios.sh --scenario 1 --db kaiwudb
./scripts/lab/run-tsbs-scenarios.sh --scenario 1 --mode read --db tdengine
```

## 读写说明

- **写（write）**：`runQueries: false`，进程内 generate + JDBC/HTTP SQL INSERT
- **读（read）**：load 完成后跑 `TsbsQuerySqlBuilder` 查询族

场景 3/4 数据量极大，建议先用缩小 scale 做连通性冒烟。
