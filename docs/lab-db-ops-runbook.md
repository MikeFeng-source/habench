# 实验室数据库安装 / 部署 / 启停运维手册

面向 habench 压测环境：把 **KaiwuDB / TiDB / PostgreSQL / MySQL / OceanBase / TDengine /
CockroachDB / Yugabyte** 的安装布局、端口、启停与清空重建命令整理在一处，便于迁到新机器后复现测试。

> 文档基准时间：2026-07-24。以现网 `10.110.105.75/76/77`（SSH `:2233`）实测为准。
> 迁到新环境时，把下文中的 IP / hostname / 路径替换成目标机即可。
> **五库 HA 迁移手册（安装·初始化·冒烟验证·启停）**：[ha-db-start-stop-migration.md](ha-db-start-stop-migration.md)。

---

## 1. 拓扑总览

| 角色 | IP | Hostname | 备注 |
|------|-----|----------|------|
| n1 | `10.110.105.75` | `server75` | 多数单机库、OB/TiDB/KW/TD 主入口 |
| n2 | `10.110.105.76` | `server76` | 三节点集群成员 |
| n3 | `10.110.105.77` | `worker77` | 三节点集群成员（hostname 不是 server77） |

| 数据库 | 拓扑 | 压测 JDBC 入口 |
|--------|------|----------------|
| KaiwuDB | 3 节点 | `75:26267` / `76:26268` / `77:26269` |
| TiDB | 3×(PD+TiKV+TiDB) | `*:4000`（MySQL 协议） |
| PostgreSQL | **仅 .75** 单机 | `75:5432` |
| MySQL | **仅 .75** 单机 | `75:3306` |
| OceanBase | 3 节点 CE | `*:2881`（MySQL 协议） |
| CockroachDB | 3 节点 | `75:26367` / `76:26368` / `77:26369` |
| Yugabyte | 3 节点 | `*:5433`（PG / YSQL） |
| TDengine | 3 dnode | Native `*:6030`；WS/REST `*:6042` |

**磁盘约定（现网）**

| 用途 | 路径 | 说明 |
|------|------|------|
| 安装 / 二进制 / 配置 | `/data/fyx/<db>/` | 可放任意盘 |
| 数据目录（建议 SSD） | `/data/fyx/ssd/<db>/...` | 压测数据、WAL/clog |
| HA 恢复脚本 | `/data/fyx/habench/` | 见仓库 `scripts/ha-node/` |

SSH：`root@<host> -p 2233`（部分组件用 `fengyouxu` 跑 tiup/obd）。

---

## 2. 端口速查

| 库 | 端口 | 用途 |
|----|------|------|
| KaiwuDB | **26267 / 26268 / 26269** | SQL（PG 协议），n1/n2/n3 |
| KaiwuDB | 8081 / 8082 / 8083 | HTTP Admin UI |
| KaiwuDB | 36357 | brpc（各节点相同端口、不同 IP） |
| TiDB | **4000** | SQL（MySQL 协议） |
| TiDB | 10080 | tidb status |
| TiDB | 2379 / 2380 | PD client / peer |
| TiDB | 20160 / 20180 | TiKV / TiKV status |
| PostgreSQL | **5432** | SQL（压测用的是 `/data/fyx` 这套，不是 apt 的 5433/5434） |
| MySQL | **3306** | SQL |
| MySQL | 33060 | X Protocol（一般不用） |
| OceanBase | **2881** | SQL（MySQL 协议） |
| OceanBase | 2882 | RPC |
| OceanBase | 2886 | obshell |
| CockroachDB | **26367 / 26368 / 26369** | SQL（PG），n1/n2/n3 |
| CockroachDB | 8091 / 8092 / 8093 | HTTP UI |
| Yugabyte | **5433** | YSQL（注意勿与本机 apt `127.0.0.1:5433` 混淆） |
| Yugabyte | 7100 / 9100 | master / tserver RPC |
| Yugabyte | 9000 / 15433 | tserver UI / yugabyted UI |
| TDengine | **6030** | taosd Native |
| TDengine | **6042** | taosAdapter REST/WebSocket（本环境非默认 6041） |
| TDengine | 6060 | taosExplorer |
| TDengine | 6043 | monitor（cfg 中 `monitorPort`） |

---

## 3. 账号与 JDBC（压测常用）

| 库 | 用户 | 密码 | 默认库 | Driver / URL 形态 |
|----|------|------|--------|-------------------|
| KaiwuDB | `root` | （空，`--insecure`） | `defaultdb` | `org.postgresql.Driver` · `jdbc:postgresql://h:p/defaultdb?sslmode=disable` |
| TiDB | `root` | （空） | `test` | `com.mysql.cj.jdbc.Driver` · `jdbc:mysql://h:4000/test?...` |
| PostgreSQL | `postgres` | `postgres`（按你们账号策略） | `postgres` | `org.postgresql.Driver` · `jdbc:postgresql://h:5432/postgres?sslmode=disable` |
| MySQL | `root` | `root` | `test` | `com.mysql.cj.jdbc.Driver` · `jdbc:mysql://h:3306/test?...` |
| OceanBase | `root@sys` | 见 obd `root_password`（本地 `config/lab.env` → `HAB_OB_PASSWORD`，勿入库） | `test` | MySQL Driver · `jdbc:mysql://h:2881/test?...` |
| TDengine | `root` | `taosdata` | `benchmark` | `com.taosdata.jdbc.TSDBDriver` · `jdbc:TAOS-WS://h:6042/` |

生成实验 YAML：

```bash
python3 .cursor/skills/habench-generate-config/scripts/generate_experiment.py \
  --db <kaiwudb|tidb|postgresql|mysql|oceanbase|tdengine> \
  --endpoints '...' --duration 10m --scene sysbench --ha false \
  -o generated/experiment-xxx.yaml
```

---

## 4. KaiwuDB（3 节点）

### 4.1 版本 / 路径

| 项 | 值 |
|----|-----|
| 版本 | V3.2.1-4-g22b241eeaf |
| 二进制 | `/data/fyx/kaiwudb/kwbase`（各节点一份） |
| 数据 | `/data/fyx/ssd/kaiwudb/kwbase-data{1,2,3}` |
| 配置脚本 | `/data/fyx/kaiwudb/start.sh`、`init.sh` |
| HA recover | `/data/fyx/habench/kaiwudb-recover.sh` + `node.env` |

| 节点 | listen | http | store | locality |
|------|--------|------|-------|----------|
| .75 | `10.110.105.75:26267` | `:8081` | `.../kwbase-data1` | `region=n1` |
| .76 | `10.110.105.76:26268` | `:8082` | `.../kwbase-data2` | `region=n2` |
| .77 | `10.110.105.77:26269` | `:8083` | `.../kwbase-data3` | `region=n3` |

`join` 三节点相同：`10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269`

### 4.2 安装（新机器）

1. 拷贝 `kwbase` 二进制与 `lib/` 到 `/data/fyx/kaiwudb/`
2. `mkdir -p /data/fyx/ssd/kaiwudb/kwbase-dataN`
3. 写好各节点 `start.sh`（或部署 `habench/node.env` + `kaiwudb-recover.sh`）

### 4.3 启动（首次 / 日常）

```bash
# 三节点分别执行（示例 n1）— 推荐 cgroup 入口（默认不限）：
bash /data/fyx/habench/lab-start/kaiwudb-start.sh
# 或 symlink：/data/fyx/kaiwudb/start.sh -> .../lab-start/kaiwudb-start.sh
# 或：bash /data/fyx/habench/kaiwudb-recover.sh
```

**仅首次空目录初始化（在 n1 执行一次）：**

```bash
cd /data/fyx/kaiwudb
./kwbase init --insecure --host=10.110.105.75:26267
./kwbase node status --insecure --host=10.110.105.75:26267
```

### 4.4 停止 / 杀死

```bash
# 优雅（若支持）
pkill -TERM kwbase
# 强制
pkill -9 kwbase
# 确认
pgrep -a kwbase || echo down
```

### 4.5 清空并重建集群

```bash
# 所有节点
pkill -9 kwbase || true
rm -rf /data/fyx/ssd/kaiwudb/kwbase-dataN/*   # 或整目录重建

# 再按 4.3：先 start 三节点，再在 n1 init
```

### 4.6 连通性

```bash
./kwbase sql --insecure --host=10.110.105.75:26267 -e 'SELECT 1'
./kwbase node status --insecure --host=10.110.105.75:26267
```

---

## 5. TiDB（tiup cluster `fyx-tidb`）

### 5.1 版本 / 路径

| 项 | 值 |
|----|-----|
| 版本 | v8.5.0 |
| 集群名 | `fyx-tidb` |
| 部署用户 | `fengyouxu` |
| tiup | `/home/fengyouxu/.tiup/bin/tiup` |
| Deploy | `/data/fyx/tidb/deploy/{pd-2379,tikv-20160,tidb-4000}` |
| Data | `/data/fyx/ssd/tidb_data/{pd-2379,tikv-20160}` |
| systemd | `pd-2379` / `tikv-20160` / `tidb-4000` |
| HA recover | `/data/fyx/habench/tidb-recover.sh` |

### 5.2 安装（新机器）

在管控机（现网 .75）用 tiup：

```bash
sudo -u fengyouxu -H bash -lc '
  export PATH=$HOME/.tiup/bin:$PATH
  # 准备 topology.yaml（三节点 PD/TiKV/TiDB，数据目录指向 SSD）
  tiup cluster deploy fyx-tidb v8.5.0 ./topology.yaml --user fengyouxu
  tiup cluster start fyx-tidb
'
```

数据目录务必写到 SSD（现网：`/data/fyx/ssd/tidb_data/...`）。

### 5.3 启动

```bash
# 推荐：整集群（cgroup 入口，默认不限）
sudo -u fengyouxu -H bash -lc 'bash /data/fyx/habench/lab-start/tidb-start.sh cluster'

# 或 tiup 直启 + reattach
sudo -u fengyouxu -H bash -lc 'export PATH=$HOME/.tiup/bin:$PATH; tiup cluster start fyx-tidb'
/data/fyx/habench/cgroup/db-reattach.sh tidb

# 单节点 systemd（HA recover 用）
bash /data/fyx/habench/lab-start/tidb-start.sh node
```

启动顺序建议：`pd` → `tikv` → `tidb`。

### 5.4 停止 / 杀死

```bash
sudo -u fengyouxu -H bash -lc 'export PATH=$HOME/.tiup/bin:$PATH; tiup cluster stop fyx-tidb'

# 单节点
systemctl stop tidb-4000 tikv-20160 pd-2379
# 强制
pkill -9 tidb-server tikv-server pd-server
```

### 5.5 清空数据（慎用）

```bash
tiup cluster stop fyx-tidb
# 各节点
rm -rf /data/fyx/ssd/tidb_data/pd-2379/* /data/fyx/ssd/tidb_data/tikv-20160/*
# 再 tiup cluster destroy / 或 redeploy + start
# 简单重建：tiup cluster destroy fyx-tidb --yes 后重新 deploy
```

### 5.6 连通性

```bash
mysql -h10.110.105.75 -P4000 -uroot -e 'SELECT VERSION(); SHOW DATABASES;'
tiup cluster display fyx-tidb
```

---

## 6. PostgreSQL（单机 .75，源码/自编 16.4）

> 注意：机器上还有 apt 的 `postgresql@14-main`（5433）、`@16-main`（5434）。
> **压测用的是** `/data/fyx/postgres` + 数据目录 `/data/fyx/ssd/postgres`，端口 **5432**。

### 6.1 版本 / 路径

| 项 | 值 |
|----|-----|
| 版本 | 16.4 |
| 二进制 | `/data/fyx/postgres/bin/postgres`（及 `pg_ctl`/`psql`） |
| 数据 | `/data/fyx/ssd/postgres` |
| systemd | `/etc/systemd/system/postgresql.service`（自定义，覆盖同名需注意与发行版冲突） |

### 6.2 安装（新机器）

```bash
# 示例：源码安装到 /data/fyx/postgres
./configure --prefix=/data/fyx/postgres && make -j && make install
mkdir -p /data/fyx/ssd/postgres
chown -R postgres:postgres /data/fyx/ssd/postgres
sudo -u postgres /data/fyx/postgres/bin/initdb -D /data/fyx/ssd/postgres
# 编辑 postgresql.conf: listen_addresses='*', port=5432
# 编辑 pg_hba.conf: 允许压测网段（现网 host all all 10.0.0.0/8 trust）
```

安装 systemd unit（现网内容）：

```ini
[Unit]
Description=PostgreSQL database server
After=network.target

[Service]
User=postgres
Group=postgres
Environment=PGDATA=/data/fyx/ssd/postgres
ExecStart=/data/fyx/postgres/bin/postgres -D /data/fyx/ssd/postgres
ExecReload=/bin/kill -HUP $MAINPID
KillMode=mixed
KillSignal=SIGINT
TimeoutSec=infinity

[Install]
WantedBy=multi-user.target
```

### 6.3 启动

```bash
systemctl start postgresql
# 或
sudo -u postgres /data/fyx/postgres/bin/pg_ctl -D /data/fyx/ssd/postgres -l /data/fyx/ssd/postgres/logfile start
```

### 6.4 停止 / 杀死

```bash
systemctl stop postgresql
# 或
sudo -u postgres /data/fyx/postgres/bin/pg_ctl -D /data/fyx/ssd/postgres stop -m fast
# 强制
pkill -9 -f '/data/fyx/postgres/bin/postgres'
```

### 6.5 清空重建

```bash
systemctl stop postgresql
rm -rf /data/fyx/ssd/postgres/*
sudo -u postgres /data/fyx/postgres/bin/initdb -D /data/fyx/ssd/postgres
# 恢复 conf / pg_hba 后 start
```

### 6.6 连通性

```bash
psql -h 10.110.105.75 -p 5432 -U postgres -c 'SELECT version();'
```

---

## 7. MySQL（单机 .75，官方二进制 8.0.41）

### 7.1 版本 / 路径

| 项 | 值 |
|----|-----|
| 版本 | 8.0.41 |
| basedir | `/data/fyx/mysql/mysql` → `mysql-8.0.41-linux-glibc2.28-x86_64` |
| 配置 | `/data/fyx/mysql/my.cnf` |
| 数据 | `/data/fyx/ssd/mysql-data` |
| systemd | `/etc/systemd/system/mysql.service` |

`my.cnf` 关键项：`port=3306`，`datadir=/data/fyx/ssd/mysql-data`，`socket=.../mysql.sock`。

### 7.2 安装（新机器）

```bash
cd /data/fyx/mysql
tar -xf mysql-8.0.41-linux-glibc2.28-x86_64.tar.xz
ln -sfn mysql-8.0.41-linux-glibc2.28-x86_64 mysql
mkdir -p /data/fyx/ssd/mysql-data
chown -R mysql:mysql /data/fyx/ssd/mysql-data
# 写 my.cnf 后初始化
mysqld --defaults-file=/data/fyx/mysql/my.cnf --initialize-insecure --user=mysql
# 安装 systemd（见现网 ExecStart）后 enable
```

### 7.3 启动

```bash
systemctl start mysql
# 等价
mysqld --defaults-file=/data/fyx/mysql/my.cnf &
```

### 7.4 停止 / 杀死

```bash
systemctl stop mysql
mysqladmin -uroot -proot shutdown   # 若已设密码
# 强制
pkill -9 mysqld
```

### 7.5 清空重建

```bash
systemctl stop mysql
rm -rf /data/fyx/ssd/mysql-data/*
mysqld --defaults-file=/data/fyx/mysql/my.cnf --initialize-insecure --user=mysql
systemctl start mysql
mysql -uroot -e "ALTER USER 'root'@'localhost' IDENTIFIED BY 'root'; CREATE DATABASE IF NOT EXISTS test;"
# 按需授权远程 root
```

### 7.6 连通性

```bash
mysql -h10.110.105.75 -P3306 -uroot -proot -e 'SELECT VERSION();'
```

---

## 8. OceanBase CE（3 节点，obd `my_ob_cluster`）

### 8.1 版本 / 路径

| 项 | 值 |
|----|-----|
| 版本 | CE 4.5.0.0 |
| 集群名 | `my_ob_cluster` / `cluster_id=1784102062` |
| obd | `/home/fengyouxu/.oceanbase-all-in-one/obd/usr/bin/obd` |
| 配置 | `/home/fengyouxu/.obd/cluster/my_ob_cluster/config.yaml` |
| home_path | `/data/fyx/oceanbase/observer`（三节点相同） |
| data_dir | `/data/fyx/ssd/oceanbase/data` |
| redo_dir | `/data/fyx/ssd/oceanbase/logs` |
| HA 脚本 | `/data/fyx/oceanbase/habench-start-observer.sh`、`/data/fyx/habench/oceanbase-*.sh` |

Zone：`.75=zone1`，`.76=zone2`，`.77=zone3`。

常用参数：`memory_limit=8G`，`datafile_size=20G`，`system_memory=2G`，`cpu_count=4`。

### 8.2 安装（新机器）

1. 安装 oceanbase-all-in-one / obd（用户 `fengyouxu`）
2. 写 `config.yaml`：`servers` 三 IP，`data_dir`/`redo_dir` 指向 SSD，`home_path` 指向 observer 安装目录
3. SSH：obd 用 `user.username=fengyouxu`，`port=2233`，密钥登录

```bash
sudo -u fengyouxu -H bash -lc '
  export PATH=$HOME/.oceanbase-all-in-one/obd/usr/bin:$PATH
  obd cluster deploy my_ob_cluster -f
  obd cluster start my_ob_cluster
  obd cluster display my_ob_cluster
'
```

### 8.3 启动

```bash
# 推荐
obd cluster start my_ob_cluster
# 单节点故障恢复（现网脚本）
bash /data/fyx/oceanbase/habench-start-observer.sh
# 或
obd cluster start my_ob_cluster -t 10.110.105.75
```

### 8.4 停止 / 杀死

```bash
obd cluster stop my_ob_cluster
# 强制（各节点）
pkill -9 observer
```

### 8.5 清空并迁到 SSD / 重建

```bash
obd cluster stop my_ob_cluster
pkill -9 observer || true
# 各节点
rm -rf /data/fyx/ssd/oceanbase/data/* /data/fyx/ssd/oceanbase/logs/*
# 更新 config.yaml 的 data_dir/redo_dir 后：
obd cluster destroy my_ob_cluster -f --confirm
obd cluster deploy my_ob_cluster -f
obd cluster start my_ob_cluster
```

> 现网曾出现 `obshell_bootstrap` 因缺 Python 模块 `obshell` 报错，但 observer 已 bootstrap、SQL 可用。以 `obclient` / `DBA_OB_SERVERS` 为准。

### 8.6 连通性

```bash
obclient -h10.110.105.75 -P2881 -uroot@sys -p'<root_password>' -e 'SELECT version(); SHOW DATABASES;'
# 建压测库
obclient ... -e 'CREATE DATABASE IF NOT EXISTS test;'
```

---

## 9. TDengine（3 dnode）

### 9.1 版本 / 路径

| 项 | 值 |
|----|-----|
| 版本 | 3.3.6.13 |
| 配置目录 | `/data/fyx/tdengine/cfg/`（`taos.cfg`、`taosadapter.toml`） |
| 数据 | `/data/fyx/ssd/tdengine-data` |
| 日志 | `/data/fyx/tdengine/log` |
| systemd | `taosd` / `taosadapter` / `taoskeeper` / `taos-explorer` |
| firstEp | `server75:6030` |
| secondEp | `server76:6030` |
| fqdn | `.75=server75`，`.76=server76`，`.77=worker77` |

**必须保证** `/etc/hosts`（或 DNS）能解析：

```text
10.110.105.75   server75
10.110.105.76   server76
10.110.105.77   worker77
```

`taosadapter.toml`：`port = 6042`（JDBC WS 用这个端口）。

### 9.2 安装（新机器）

按 TDengine 官方包安装 `taosd`/`taosadapter`，把 `dataDir` 指到 SSD，三节点 `firstEp` 相同，`fqdn` 为本机 hostname。

### 9.3 启动（空集群首次）

```bash
# 1) 只先启 firstEp
ssh server75 'systemctl start taosd'
taos -h server75 -s "show dnodes;"

# 2) 注册另外两个 dnode（在 firstEp 上）
taos -h server75 -s "CREATE DNODE 'server76:6030';"
taos -h server75 -s "CREATE DNODE 'worker77:6030';"

# 3) 启动其余节点 + adapter
ssh server76 'systemctl start taosd taosadapter'
ssh worker77 'systemctl start taosd taosadapter'
ssh server75 'systemctl start taosadapter taoskeeper taos-explorer'

taos -h server75 -s "show dnodes;"
```

日常已有数据时：三节点直接 `systemctl start taosd taosadapter` 即可。

### 9.4 停止 / 杀死

```bash
systemctl stop taosd taosadapter taoskeeper taos-explorer
pkill -9 taosd taosadapter taoskeeper taosexplorer
```

### 9.5 清空重建

```bash
# 所有节点
systemctl stop taosd taosadapter taoskeeper taos-explorer
pkill -9 taosd taosadapter || true
rm -rf /data/fyx/ssd/tdengine-data
mkdir -p /data/fyx/ssd/tdengine-data
# 再按 9.3 首次流程
taos -h server75 -s "CREATE DATABASE IF NOT EXISTS benchmark keep 365 duration 10 buffer 32;"
```

### 9.6 连通性

```bash
taos -h server75 -s "show dnodes; show mnodes;"
curl -u root:taosdata -d 'show dnodes' http://10.110.105.75:6042/rest/sql
```

---

## 10. CockroachDB（3 节点）

### 10.1 路径 / 端口

| 项 | 值 |
|----|-----|
| 二进制 | `/data/fyx/cockroachdb/cockroach` |
| 启动脚本 | `/data/fyx/cockroachdb/start.sh`（每节点不同） |
| 数据 | `/data/fyx/ssd/cockroachdb/cockroachdb-data{1,2,3}` |
| SQL | `75:26367` / `76:26368` / `77:26369` |
| HA | `cockroachdb-recover.sh` + `node.env.cockroachdb` |

### 10.2 启动 / 停止

```bash
# 各节点
bash /data/fyx/cockroachdb/start.sh
# 或：bash /data/fyx/habench/cockroachdb-recover.sh

pkill -9 -x cockroach || true
```

N1 `start.sh` 要点：`--listen-addr=...:26367 --store=.../cockroachdb-data1 --join=75:26367,76:26368,77:26369 --locality=region=n1`。

### 10.3 连通性

```bash
psql -h 10.110.105.75 -p 26367 -U root -d defaultdb -c 'SELECT 1'
```

---

## 11. YugabyteDB（3 节点）

### 11.1 路径 / 端口

| 项 | 值 |
|----|-----|
| Home | `/data/fyx/yugabyte/yugabyte-2026.1.0.0` |
| base_dir | `/data/fyx/ssd/yugabyte/node{75,76,77}` |
| 运行用户 | **`fengyouxu`（禁止 root 启）** |
| YSQL | `*:5433` |
| HA | `yugabyte-inject.sh` / `yugabyte-recover.sh` + `node.env.yugabyte` |

### 11.2 启动 / 停止

```bash
# 推荐走 recover（会清 root shm、chown、用 fengyouxu 启）
bash /data/fyx/habench/yugabyte-recover.sh

# 手动（示例 N1 join N2）
runuser -u fengyouxu -- bash -lc '
  cd /data/fyx/yugabyte/yugabyte-2026.1.0.0
  ./bin/yugabyted start --advertise_address=10.110.105.75 \
    --base_dir=/data/fyx/ssd/yugabyte/node75 --join=10.110.105.76
'

runuser -u fengyouxu -- \
  /data/fyx/yugabyte/yugabyte-2026.1.0.0/bin/yugabyted stop \
  --base_dir=/data/fyx/ssd/yugabyte/node75
```

**若曾用 root 启过导致 YSQL Not Ready：**

```bash
rm -f /dev/shm/yb_shm-*
chown -R fengyouxu:fengyouxu /data/fyx/ssd/yugabyte/node75
# 再 recover / start
```

### 11.3 连通性

```bash
PGPASSWORD=yugabyte psql -h 10.110.105.75 -p 5433 -U yugabyte -d yugabyte -c 'SELECT 1'
```

---

## 12. 通用：进程名（故障注入 / chaos）

| 库 | 杀进程名（`pkill` / blade） | 备注 |
|----|---------------------------|------|
| KaiwuDB | `kwbase` | recover：`kaiwudb-recover.sh` |
| TiDB | `tidb-server` + `tikv-server` | node-process；`tidb-inject.sh` |
| PostgreSQL | `postgres`（注意别误杀 apt 实例） | 建议 `systemctl stop postgresql` |
| MySQL | `mysqld` | `systemctl stop mysql` |
| OceanBase | `observer` | recover：`oceanbase-recover.sh` |
| CockroachDB | `cockroach` | recover：`cockroachdb-recover.sh` |
| Yugabyte | `yugabyted` + `yb-tserver` + `yb-master` | `yugabyte-inject.sh` |
| TDengine | `taosd` | `systemctl start taosd` |

仓库 HA 脚本说明：[`scripts/ha-node/README.md`](../scripts/ha-node/README.md)。  
五库迁移手册：[ha-db-start-stop-migration.md](ha-db-start-stop-migration.md)。

---

## 13. 迁到新服务器的检查清单

1. **机器**：≥3 台（若只要 PG/MySQL 可 1 台）；SSD 挂载到统一前缀（建议仍用 `/data/fyx/ssd`）。
2. **网络**：节点互通；SSH `:2233`（或改文档/脚本里的端口）；开放上表端口。
3. **主机名**：TDengine / 部分组件依赖 hostname；写好 `/etc/hosts`。
4. **用户**：`fengyouxu`（tiup/obd/YB）、`mysql`、`postgres`、`root`。
5. **按库安装**：复制二进制或用 tiup/obd/官方包；**数据目录一律落 SSD**。
6. **账号与库**：建好 `test` / `benchmark` / `defaultdb` / `yugabyte` 等；改密码则同步实验 YAML。
7. **HA 脚本**：`python3 scripts/ha-node/install_bundle.py ...` 下发 `/data/fyx/habench/`（`node.env.<db>`）；可选 `--with-lab-start --with-cgroup`。
8. **cgroup（可选）**：见 §14；默认不限速，配置见 `config/resource-profiles.yaml`。
9. **验证**：每库「连通性」+ `./scripts/ha-node/verify-kill-recover.sh --db <db>`。
10. **发压机**：Console 能 SSH 到 DB 节点（HA）；入口 `run-ha-experiment.sh`。

### 路径替换建议

| 变量 | 现网值 | 新环境 |
|------|--------|--------|
| `LAB_PREFIX` | `/data/fyx` | 自定义 |
| `SSD_PREFIX` | `/data/fyx/ssd` | 自定义 SSD |
| `N1/N2/N3` | `10.110.105.75/76/77` | 新 IP |
| `SSH_PORT` | `2233` | 新 SSH 端口 |

---

## 14. cgroup2 资源限制（每库独立、默认不限）

各库启动脚本统一经 `scripts/cgroup/db-start.sh`；**默认 `unlimited`（不限制）**，与现网行为一致。启用后每库在当节点有独立 cgroup（总体 CPU/内存上限），多库可同时运行。

| 项 | 路径 |
|----|------|
| 配置 | 仓库 `config/resource-profiles.yaml` |
| 远端工具 | `/data/fyx/habench/cgroup/` |
| 启动入口 | `/data/fyx/habench/lab-start/<db>-start.sh` |

### 14.1 部署（压测空闲时）

```bash
# 方式 A：随 HA bundle 下发
python3 scripts/ha-node/install_bundle.py \
  --bundle generated/ha-node-bundle \
  --remote-dir /data/fyx/habench \
  --ssh-port 2233 --with-lab-start --with-cgroup

# 方式 B：仅 cgroup
./scripts/cgroup/install-to-lab.sh

# 各节点一次性（root）
ssh -p 2233 root@10.110.105.75 'bash /data/fyx/habench/cgroup/setup-cgroup2.sh'
```

### 14.2 启用限制

```bash
# 会话级
export HAB_CGROUP_PROFILE=medium-16c32g

# 或单次
/data/fyx/habench/cgroup/db-start.sh kaiwudb --profile small-4c8g -- /data/fyx/kaiwudb/start-inner.sh

# 或改 resource-profiles.yaml 里 db_defaults.kaiwudb
```

Profile：`small-4c8g` / `medium-16c32g` / `large-32c64g` / `unlimited`（默认）。

### 14.3 各库启动（推荐入口）

| 库 | 命令 |
|----|------|
| KaiwuDB | `bash /data/fyx/habench/lab-start/kaiwudb-start.sh`（可 symlink 为 `kaiwudb/start.sh`） |
| TiDB | `bash .../lab-start/tidb-start.sh node` 或 `cluster` |
| PostgreSQL | `bash .../lab-start/postgresql-start.sh` |
| MySQL | `bash .../lab-start/mysql-start.sh` |
| OceanBase | `bash .../lab-start/oceanbase-start.sh observer` |
| TDengine | `bash .../lab-start/tdengine-start.sh all` |
| CockroachDB | `bash .../lab-start/cockroachdb-start.sh` |
| Yugabyte | `bash .../lab-start/yugabyte-start.sh` |

HA recover 脚本在检测到 `cgroup/` 后会自动 `db-reattach`。不带 `--profile` 时沿用该库上次写下的 stamp，并继续由 `limit-keeper.sh` 保持上限；只有 `--profile unlimited` 会清掉上限。

正式矩阵在**开启该轮次数据库之前**会停掉同机其它库（`scripts/lab/isolate-round-db.sh`，由 `run-a-suite.sh` 默认调用）。有数字配额时，报告里的 CPU、内存以 `cpu.max` / `memory.max` 为总量。跳过独占：`--no-isolate` 或 `HAB_ISOLATE_DB=0`。

### 14.4 状态

```bash
/data/fyx/habench/cgroup/db-status.sh kaiwudb
```

---

## 15. 一键状态巡检（现网示例）

在任意能 SSH 的机器上：

```bash
for h in 75 76 77; do
  echo "==== 10.110.105.$h ===="
  ssh -p 2233 root@10.110.105.$h '
    echo -n "kwbase: "; pgrep -c kwbase; ss -lnt | grep -E "26267|26268|26269" || true
    echo -n "tidb: "; pgrep -c tidb-server; ss -lnt | grep ":4000" || true
    echo -n "ob: "; pgrep -c observer; ss -lnt | grep ":2881" || true
    echo -n "crdb: "; pgrep -c cockroach; ss -lnt | grep -E "26367|26368|26369" || true
    echo -n "yb: "; pgrep -c yb-tserver; ss -lnt | grep "10.110.105" | grep ":5433" || true
    echo -n "taosd: "; pgrep -c taosd; ss -lnt | grep ":6030" || true
  '
done
```

---

## 16. 相关文档

- cgroup 脚本：[`scripts/cgroup/README.md`](../scripts/cgroup/README.md)
- lab 启动入口：[`scripts/lab-start/README.md`](../scripts/lab-start/README.md)

- HA 五库迁移手册：[ha-db-start-stop-migration.md](ha-db-start-stop-migration.md)
- HA 节点脚本：[`scripts/ha-node/README.md`](../scripts/ha-node/README.md)
- 实验配置生成：`.cursor/skills/habench-generate-config/SKILL.md`
- 故障类型：`.cursor/skills/habench-fault-types/SKILL.md`
- JDBC properties 说明：[PROPERTIES.md](PROPERTIES.md)
