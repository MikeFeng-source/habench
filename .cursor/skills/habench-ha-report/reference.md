# 数据来源

| 报告项 | 来源 |
|--------|------|
| 实验指标 / 时间线 / 对账 | `GET /api/experiments/current` |
| JDBC / recoverCommand | `current.environment`（新 JAR 发布）或 `--experiment-yaml` |
| 库名 | meta / JDBC URL 推断（defaultdb+26267→KaiwuDB） |
| 库版本 | `--meta` 或 `--collect-hw` 远程 `kwbase version` / `SELECT version()` |
| 硬件 | `--meta.nodes` 或 `--collect-hw` SSH（nproc/free/lscpu/lsblk） |
| TPS 图 | `POST /api/ts/query` → `jdbc.driver.tps` + markers 竖线 |

## environment（API）

新版本 `ExperimentStatePublisher` 会写入：

```json
{
  "environment": {
    "connection_strategy": "multi-host",
    "connections": [{"name":"cluster","url":"jdbc:...","user":"root"}],
    "chaos": {
      "ssh_user": "root",
      "ssh_port": 2233,
      "cycle_interval_sec": 240,
      "blade_targets": [
        {"target_host":"10.110.105.75","recover_command":"...","process_name":"kwbase"}
      ]
    }
  }
}
```

已结束的旧实验需 `--experiment-yaml` 补齐。
