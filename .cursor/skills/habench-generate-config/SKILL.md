---
name: habench-generate-config
description: >-
  Generate runnable habench experiment YAML from database name, JDBC/PG
  endpoints, scene (sysbench/tpcc/tsbs), duration, and HA fault-injection flags.
  Use when the user asks to generate 测试配置, experiment YAML, 发压配置, HA 压测
  profile, or gives db + host:port + duration + scene + 是否高可用.
---

# habench 测试配置生成

根据用户给定的数据库、连接地址、场景、时长、是否高可用等参数，生成**可直接交给**
`runExperiment.sh` 执行的实验 YAML。

## 何时使用

- 用户给出：库名 / 协议 / 节点地址 / 时长 / 场景 / 是否 HA 故障注入
- 用户说「生成压测配置」「生成 experiment YAML」「发压配置文件」

## 必做流程

1. 解析参数（缺省见下表）；有歧义只问缺口，不发散。
2. **优先执行生成脚本**（勿手写长 YAML，避免字段漂移）：

```bash
python3 ~/.cursor/skills/habench-generate-config/scripts/generate_experiment.py \
  --db <kaiwudb|postgresql|tdengine|tidb|mysql> \
  --protocol <auto|pg|mysql> \
  --endpoints 'host1:port1,host2:port2,...' \
  --duration <10m|600s|1h> \
  --scene <sysbench|tpcc|tsbs> \
  --ha <true|false> \
  -o <输出路径.yaml>
```

3. 把生成文件路径、运行命令、HA 前置条件（SSH / blade / recoverCommand）告诉用户。
4. 若仓库已 `mvn package`，建议输出到：
   `{HABENCH_HOME}/target/run/profiles/` 或仓库 `generated/`。

## 参数约定

| 参数 | 必填 | 说明 | 默认 |
|------|------|------|------|
| `--db` | 是 | `kaiwudb` / `postgresql` / `tdengine` / `tidb` / `mysql` | — |
| `--protocol` | 否 | `auto` / `pg` / `mysql` | `auto` |
| `--endpoints` | 是 | `host:port` 逗号分隔 | — |
| `--duration` | 是 | `10m` / `600s` / `1h` | — |
| `--scene` | 否 | `sysbench` / `tpcc` / `tsbs` | `sysbench` |
| `--ha` | 否 | 高可用故障注入 | `false` |
| `--chaos-mode` | 否 | `auto`→HA 时用 `chaosblade` | `auto` |
| `--database` / `--user` / `--password` | 否 | 按 db 预设 | 见 reference |
| `--process-name` | 否 | ChaosBlade 进程名 | kaiwudb→`kwbase` |
| `--ssh-user` / `--ssh-port` | 否 | 远程 ChaosBlade SSH | `root` / `22`（你们环境常见 `2233`） |
| `--use-sql-port` | 否 | 是否用端口反查 PID | 默认 `false`（用 processName，避免 ss 误报） |
| `--recover-command` | 否 | kill 后拉起命令 | 占位 systemctl |

DB 预设（JDBC / 库名 / 用户）见 [reference.md](reference.md)。

## 示例（用户原话等价）

> kaiwudb、pg 协议、10.110.105.75:26267 / .76:26268 / .77:26269，
> 时长 10 分钟，场景 sysbench，高可用故障注入。

```bash
python3 ~/.cursor/skills/habench-generate-config/scripts/generate_experiment.py \
  --db kaiwudb \
  --protocol pg \
  --endpoints '10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269' \
  --duration 10m \
  --scene sysbench \
  --ha true \
  -o generated/experiment-sysbench-kaiwudb-ha-10m.yaml
```

执行：

```bash
cd <repo>/target/run
./runExperiment.sh ../../generated/experiment-sysbench-kaiwudb-ha-10m.yaml
# 或先把 YAML 拷到 profiles/ 再相对路径执行
```

HA 前置：各节点可 SSH、`blade` 可用、进程名匹配（默认 `kwbase`）、按需改 `recoverCommand`。

## Agent 规则

- 生成后**展示摘要**：节点数、durationSec、chaos.mode、输出路径、运行命令。
- `--ha true` 时提醒：会远程杀进程，需用户确认环境安全。
- 不要把厂商细节写进「默认 PostgreSQL」样例；KaiwuDB 用 `--db kaiwudb`。
- 字段含义不确定时读 [reference.md](reference.md)，或仓库 `docs/ARCHITECTURE.md`。

## 更多

- 参数与 JDBC 预设：[reference.md](reference.md)
- 示例对话与输出说明：[examples.md](examples.md)
