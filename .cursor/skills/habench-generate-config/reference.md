# 参数与 JDBC 预设

## DB 预设

| `--db` | JDBC driver | URL 形态 | 默认库 | 默认用户/密码 | 进程名 | TSBS target |
|--------|-------------|----------|--------|---------------|--------|-------------|
| `kaiwudb` | `org.postgresql.Driver` | `jdbc:postgresql://host:port/defaultdb?sslmode=disable` | `defaultdb` | `root` / 空 | `kwbase` | `kaiwudb2.0` |
| `postgresql` | `org.postgresql.Driver` | `jdbc:postgresql://host:port/postgres?sslmode=disable` | `postgres` | `postgres` / `postgres` | `postgres` | `postgresql` |
| `tdengine` | `com.taosdata.jdbc.TSDBDriver` | `jdbc:TAOS-WS://host:port/` | `benchmark` | `root` / `taosdata` | `taosd` | `TDengine` |
| `tidb` | `com.mysql.cj.jdbc.Driver` | `jdbc:mysql://host:port/test?...` | `test` | `root` / 空 | `tidb-server` | `mysql` |
| `mysql` | `com.mysql.cj.jdbc.Driver` | `jdbc:mysql://host:port/test?...` | `test` | `root` / 空 | `mysqld` | `mysql` |

别名：`kwdb`/`kwbase` → `kaiwudb`；`pg`/`postgres` → `postgresql`；`pingcap` → `tidb`。

TiDB HA recover：默认 `systemctl start tidb-<sqlPort>`（tiup 部署单元，如 `tidb-4000`）。JDBC 用 per-node + `round-robin`。

## 时长 → phases

| `--ha` | 映射 |
|--------|------|
| `false` | `warmingUpSec` ≈ 10% 时长，`steadySec` = 剩余 − post，`postSteadySec` ≈ 30 |
| `true` | `loadDurationSec` = 总时长，`warmingUpSec` ≈ 10%（封顶 120），`steadySec: 0`，打开 recovery/degrade 超时 |

## HA → chaos

| `--ha` | `--chaos-mode` | 结果 |
|--------|----------------|------|
| `false` | * | `mode: noop` |
| `true` | `auto` / `chaosblade` | 远程 `kill-db-process`，每节点一条 `bladeTargets`（host + processName + sqlPort），`cycleIntervalSec` 默认约 duration/5（60–120） |
| `true` | `docker` | 本地 docker 停容器模板（需自行对齐 compose） |
| `true` | `noop` | 仅 HA verify 相位，不注入故障 |

生成后若只有进程名没有 PID，目标机需能 `pidof <processName>`；不可逆 kill 必须配置可用的 `recoverCommand`。

## 场景 → driver

| `--scene` | driver.type | HA 时额外 |
|-----------|-------------|----------|
| `sysbench` | sysbench | insert-only mix；snapshot `sbtest1..4`；`accountingHa` |
| `tpcc` | tpcc | accounting 表集合；需 props / schema 已就绪 |
| `tsbs` | tsbs | `target` 取 DB 预设；默认可关 snapshot/verify |

## 运行前置

1. 仓库已构建：`./scripts/build.sh` 或 `mvn -Dskip.ui=true package`
2. 工作目录：`target/run`
3. 按需准备 `props.*.local`（`propertiesFile` 指向的文件）
4. HA + chaosblade：节点 SSH、blade、进程名/拉起命令已验证
