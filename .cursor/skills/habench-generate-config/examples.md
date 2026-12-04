# 示例

## 1. KaiwuDB 三节点 + Sysbench + HA 10 分钟

**用户输入：**

- 数据库：kaiwudb  
- 协议：pg  
- 地址：`10.110.105.75:26267`、`10.110.105.76:26268`、`10.110.105.77:26269`  
- 时长：10 分钟  
- 场景：sysbench  
- 高可用故障注入：是  

**命令：**

```bash
python3 ~/.cursor/skills/habench-generate-config/scripts/generate_experiment.py \
  --db kaiwudb --protocol pg \
  --endpoints '10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269' \
  --duration 10m --scene sysbench --ha true \
  --ssh-port 2233 \
  --kwbase-home '/path/on/db/host/to/kwbase/bin' \
  -o generated/experiment-sysbench-kaiwudb-ha-10m.yaml
```

**期望要点：**

- 1 条 `connections` multi-host URL（三主机写在同一 JDBC URL，`connectionStrategy: multi-host`）
- 若需每节点一条 URL：加 `--jdbc-mode per-node`
- `phases.loadDurationSec: 600`
- `chaos.sshPort: 2233`，每节点独立 `recoverCommand`（真实 `kwbase start`，禁止 `systemctl … || true`）
- `driver.type: sysbench`，insert-only mix
- `--kwbase-home` 必须是 **75/76/77 上** 的路径，不是压测机本机路径

## 2. 本地 PostgreSQL 冒烟（无 HA）

```bash
python3 ~/.cursor/skills/habench-generate-config/scripts/generate_experiment.py \
  --db postgresql --protocol pg \
  --endpoints '127.0.0.1:5432' \
  --duration 5m --scene sysbench --ha false \
  -o generated/experiment-sysbench-pg-5m.yaml
```

## 3. 只改密码 / 进程名

```bash
python3 ~/.cursor/skills/habench-generate-config/scripts/generate_experiment.py \
  --db kaiwudb \
  --endpoints '10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269' \
  --duration 10m --scene sysbench --ha true \
  --user root --password '' \
  --process-name kwbase \
  --recover-command 'systemctl start kwbase || true' \
  -o generated/experiment-sysbench-kaiwudb-ha-10m.yaml
```
