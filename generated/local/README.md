# Local smoke profiles

## IoTDB 2.x TSBS（本机 3 DataNode）

前提：本机 `127.0.0.1:6667/6668/6669` 集群已起（CLI：`start-cli.sh -h 127.0.0.1 -p 6667 -sql_dialect table`）。

| 文件 | 用途 |
|------|------|
| `tsbs-iotdb-local-write-smoke.yaml` | 小规模写（scale=10 · 1h 模拟窗） |
| `tsbs-iotdb-local-read-smoke.yaml` | 写后查询（`single-groupby-1-1-1` × 20） |

```bash
mvn -Dskip.ui=true -DskipTests package
cp -n src/main/resources/props.iotdb.local.example target/run/props.iotdb.local
# 或确保 props.iotdb.local 含 sql_dialect=table

cd target/run
./runExperiment.sh ../../generated/local/tsbs-iotdb-local-write-smoke.yaml
./runExperiment.sh ../../generated/local/tsbs-iotdb-local-read-smoke.yaml
```

JDBC 需 **2.0.x**（与服务端 2.0.11 对齐）；habench `pom.xml` 已钉 `iotdb-jdbc:2.0.11`。
URL 必须带 `?sql_dialect=table`（默认 tree 方言不支持 `USE` / `CREATE TABLE`）。
查询侧使用 `DATE_BIN(1m, time)`（勿用 `'1 minute'` 字符串）。

本地已验证（2026-09-24）：write **3600 rows** COMPLETED；read **query phase ok=20** COMPLETED。

## TDengine 3.x TSBS（本机 3 dnode，仅原生 JDBC）

| dnode | JDBC URL |
|-------|----------|
| 1 | `jdbc:TAOS://127.0.0.1:6030/`（`tdnode1`） |
| 2 | `jdbc:TAOS://127.0.0.1:6130/` |
| 3 | `jdbc:TAOS://127.0.0.1:6230/` |

驱动：`com.taosdata.jdbc.TSDBDriver`（不依赖 taosadapter / `TAOS-WS`）。

| 文件 | 用途 |
|------|------|
| `tsbs-tdengine-local-write-smoke.yaml` | 小规模写 |
| `tsbs-tdengine-local-read-smoke.yaml` | 写 + `single-groupby-1-1-1` × 20 |

```bash
cp -f src/main/resources/props.tdengine.local.example target/run/props.tdengine.local
cd target/run
./runExperiment.sh ../../generated/local/tsbs-tdengine-local-write-smoke.yaml
./runExperiment.sh ../../generated/local/tsbs-tdengine-local-read-smoke.yaml
```

本地已验证（2026-09-28，原生 JDBC）：write **3600 rows**；read **query phase ok=20 fail=0**。  
Loader 修复：每连接 `USE db`、INSERT 前刷子表、`CREATE TABLE IF NOT EXISTS`、建库 `KEEP 36500`。


## KaiwuDB TSBS（本机 3 节点 · PG-wire）

前提：`127.0.0.1:26267/26268/26269` 已初始化且 `is_live=true`。

| 文件 | 用途 |
|------|------|
| `tsbs-kaiwudb-local-write-smoke.yaml` | 小规模写（`target: kaiwudb2.0` · TS DATABASE `benchmark`） |
| `tsbs-kaiwudb-local-read-smoke.yaml` | 写 + `single-groupby-1-1-1` × 20 |

```bash
cp -n src/main/resources/props.kaiwudb.local.example target/run/props.kaiwudb.local
cd target/run
./runExperiment.sh ../../generated/local/tsbs-kaiwudb-local-write-smoke.yaml
./runExperiment.sh ../../generated/local/tsbs-kaiwudb-local-read-smoke.yaml
```

本地已验证（2026-09-24）：write **3600 rows** COMPLETED（`SELECT count(*) FROM benchmark.cpu` → 3600）。  
读冒烟：集群需保持 `26267/8/9` 监听；当前若 connection refused，先拉起 KaiwuDB 再跑 read YAML。

## InfluxDB 3.x TSBS（本机 HTTP SQL :8181）

**注意**：systemd 的 `influxdb.service` 是 **2.x :8086**，habench TSBS 走 **3.x** `/api/v3/query_sql`（默认 `127.0.0.1:8181`）。需单独起：

```bash
~/.influxdb/influxdb3 serve --node-id local-node --object-store file \
  --data-dir ~/.influxdb/data --http-bind 127.0.0.1:8181
# 首次：create token --admin，再 create database benchmark --token <tok>
```

| 文件 | 用途 |
|------|------|
| `tsbs-influxdb-local-write-smoke.yaml` | 小规模写（scale=10 · 1h 模拟窗） |
| `tsbs-influxdb-local-read-smoke.yaml` | 写 + `single-groupby-1-1-1` × 20 |

```bash
cp -f src/main/resources/props.influxdb.local.example target/run/props.influxdb.local
# password=<admin token>；YAML connections.password / tsbs.password 同步
cd target/run
./runExperiment.sh ../../generated/local/tsbs-influxdb-local-write-smoke.yaml
./runExperiment.sh ../../generated/local/tsbs-influxdb-local-read-smoke.yaml
```

password 字段携带 Bearer token（见 `InfluxSqlExecutor`）。  
写入走 `/api/v3/write_lp`（Core 不支持 SQL `INSERT`/`CREATE TABLE`）；查询仍用 `/api/v3/query_sql`（时间条件用 `to_timestamp_millis`）。

本地已验证（2026-09-28）：write **3600 rows** · `SELECT COUNT(*) FROM cpu` → 3600；read **query phase ok=20 fail=0**。