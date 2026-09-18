# TSBS 四场景正式对比（时序库）

来源：飞书 [TSBS性能测试工具裸机安装使用说明](https://zzqonnd3sc.feishu.cn/wiki/Xaeow1oegihG1Hka0Nlc6Ge4nLc)

| 场景 | scale | 时间窗 | 说明 |
|------|-------|--------|------|
| 1 | 100 | 31 天 | 小规模长窗口 |
| 2 | 4,000 | 4 天 | 中规模 |
| 3 | 100,000 | 3 小时 | 大规模短窗口 |
| 4 | 1,000,000 | 3 分钟 | 超大规模 burst |

**支持库：** KaiwuDB、TDengine、IoTDB、InfluxDB（全部 SQL 写入；InfluxDB 3.x HTTP SQL）

**公共参数：** `cpu-only` · `columns=10` · `orderQuantity=10` · `insertType=insert` · `workers=10`

## 生成 YAML

```bash
python3 scripts/lab/generate_tsbs_scenarios.py
```

产出：`tsbs-{db}-scenario-{1..4}-{write|read}.yaml`

## 跑场景

```bash
mvn -DskipTests package
./scripts/lab/run-tsbs-scenarios.sh --scenario 1 --db kaiwudb
./scripts/lab/run-tsbs-scenarios.sh --scenario 1 --mode read --db tdengine
```

## 读写说明

- **写（write）**：`runQueries: false`，进程内 generate + JDBC/HTTP SQL INSERT
- **读（read）**：load 完成后跑 `TsbsQuerySqlBuilder` 查询族（`single-groupby-*`、`double-groupby-*`、`cpu-max-all-*`、`high-cpu-*`、`lastpoint`、`groupby-orderby-limit`）

场景 3/4 数据量极大，建议先用 `--scale` 缩小 YAML 做连通性冒烟。
