# 实验室数据库版本与连接配置

**环境主机：** 10.110.105.75 / 76 / 77  
**采集时间：** 2026-09-29  
**说明：** 密码/Token 在文档中脱敏；完整凭据见 75 上 `target/run/props.*`（勿提交明文 token 到 git）。

## 版本矩阵

| 产品 | 版本（实测） | 协议 / 端口（75 主，集群则列 76/77） | 部署路径（75） |
|------|--------------|--------------------------------------|----------------|
| **PostgreSQL** | **16.4**（客户端 psql 16.15） | PG `:5432` | `/data/fyx/postgres*` |
| **MySQL** | **8.0.41**（客户端 8.0.46） | MySQL `:3306` | `/data/fyx/mysql` |
| **TiDB** | **v8.5.0**（`8.0.11-TiDB-v8.5.0`） | MySQL `:4000`（status `:10080`） | `/data/fyx/tidb` |
| **KaiwuDB** | **CCLV3.2.2_BETA1-325-ga9bf6d7a4f** | PG `:26267` / `:26268` / `:26269` | `/data/fyx/kaiwudb` |
| **OceanBase** | **4.5.0.0**（来自 A5 报告） | MySQL `:2881`（75/76/77） | `/data/fyx/oceanbase` |
| **CockroachDB** | **v25.4.3** | PG `:26367` / `:26368` / `:26369` | `/data/fyx/cockroachdb` |
| **YugabyteDB** | **2026.1.0.0**（PG 15.12-YB-…） | YSQL `:5433`（三节点同端口） | `/data/fyx/yugabyte` |
| **TDengine** | **3.3.6.13** Community | Restful JDBC `:6042`（adapter）；native/WS 易踩 FQDN | `/data/fyx/tdengine` |
| **Apache IoTDB** | **2.0.10**（ConfigNode+DataNode） | JDBC `:6667`，**必须** `sql_dialect=table`；驱动要用 **iotdb-jdbc 2.0.x** | `/data/fyx/iotdb` |
| **InfluxDB 3 Core** | **3.11.2** | HTTP `:8181`；鉴权 Bearer admin token | `/data/fyx/influxdb`，数据 `/data/fyx/ssd/influxdb-data` |

实验室节点角色：压测驱动与部分单机库在 **75**；分布式库在 **75/76/77**。

---

## JDBC / HTTP 连接（habench 实验常用）

### PostgreSQL
```
jdbc:postgresql://10.110.105.75:5432/postgres?sslmode=disable&...
user: postgres
props: props.postgresql.local
```

### MySQL
```
jdbc:mysql://10.110.105.75:3306/test?useSSL=false&allowPublicKeyRetrieval=true&rewriteBatchedStatements=true&...
user: root
props: props.mysql.local
```

### TiDB（三节点）
```
jdbc:mysql://10.110.105.75|76|77:4000/test?useSSL=false&...&tcpKeepAlive=true&...
user: root
props: props.tidb.local
```

### KaiwuDB（三节点 PG 协议）
```
jdbc:postgresql://10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269/defaultdb
  ?sslmode=disable&loadBalanceHosts=true&targetServerType=any&...
user: root
props: props.cluster.local（实验 YAML 内嵌 multi-host URL）
```

### OceanBase（三节点）
```
jdbc:mysql://10.110.105.75|76|77:2881/test?useSSL=false&...&characterEncoding=utf-8&...
user: root@sys
props: props.oceanbase.local
```

### CockroachDB（三节点）
```
jdbc:postgresql://10.110.105.75:26367,10.110.105.76:26368,10.110.105.77:26369/defaultdb
  ?sslmode=disable&loadBalanceHosts=true&targetServerType=any&...
user: root
```

### Yugabyte（三节点 YSQL）
```
jdbc:postgresql://10.110.105.75:5433,10.110.105.76:5433,10.110.105.77:5433/yugabyte
  ?sslmode=disable&loadBalanceHosts=true&targetServerType=any&...
user: yugabyte（以 YAML/props 为准）
```

### TDengine（A7 正式：Restful）
```
jdbc:TAOS-RS://10.110.105.75|76|77:6042/
driver: com.taosdata.jdbc.rs.RestfulDriver
user: root / password: taosdata
props: props.tdengine.local
```
说明：原生 `:6030` / `TAOS-WS` 在跨机时常因 FQDN 失败，正式矩阵用 Restful `:6042`。

### IoTDB（A7：表模型）
```
jdbc:iotdb://10.110.105.75|76|77:6667?sql_dialect=table
driver: org.apache.iotdb.jdbc.IoTDBDriver
user: root / password: root
props: props.iotdb.local
```
**注意：** URL 用 `host:port?k=v`（不要 `/?`）；classpath 需 **iotdb-jdbc/thrift/service-rpc 2.0.x + tsfile 2.x + libthrift 0.23**，不可混用 1.3.x。

### InfluxDB 3
```
http://10.110.105.75:8181
password: <admin API token>   # 来自 /data/fyx/ssd/influxdb-data/admin-token.txt
props: props.influxdb.local
```
生成 YAML：`scripts/lab/generate_tsbs_scenarios.py` 会自动读 token 文件 / `INFLUX_TOKEN`。

---

## 与矩阵 suite 的对应关系

| Suite | 覆盖库 |
|-------|--------|
| A1 | PostgreSQL, MySQL |
| A2 / A4 / A5 / A6 | + TiDB, KaiwuDB, OceanBase, CockroachDB, Yugabyte |
| A3 | PostgreSQL, MySQL, TiDB |
| A7 | KaiwuDB, TDengine, IoTDB, InfluxDB |

事务/OLTP 与时序产品能力边界见 `DbCapabilityRegistry`（正式 TSBS 仅时序库）。

---

## 运维提示

- SSH：实验室统一 **`HAB_SSH_PORT=2233`**（host metrics / collect-hw / ChaosBlade）。
- habench UI：75 上常驻 `127.0.0.1:8080`（与 KaiwuDB Admin 端口可能不同）。
- 实验 JVM：`runExperiment.sh` 默认 `-Xms512m -Xmx4g`（`HABENCH_JAVA_OPTS` 可覆盖）。
- 同步报告：权威仍在 75 ` /data/fyx/habench/generated/reports/`；本地镜像见同级目录说明。
