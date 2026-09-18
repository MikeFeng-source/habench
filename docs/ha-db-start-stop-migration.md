# HA 五库迁移：安装 · 初始化 · 初始验证

面向 **KaiwuDB / TiDB / OceanBase / CockroachDB / Yugabyte** 三节点 HA 压测环境。  
迁到新机时按本文顺序做完「压测机 → 库机脚本 → 冒烟 → 短发压」，再跑长时对照。

> 基准环境（2026-07-24）：库机 `10.110.105.75/76/77`，SSH `root@host -p 2233`  
> 各库**完整安装部署**见 [lab-db-ops-runbook.md](lab-db-ops-runbook.md)  
> 各库**日常启停命令**见本文 §6；故障类型定义见 skill `habench-fault-types`

**推荐阅读顺序（迁移当天）**

1. §0 改变量  
2. §1 压测机依赖与编译  
3. §2 SSH 免密与网络  
4. §3 库侧连通性（集群应已装好）  
5. §4 安装 HA 脚本 + `node.env`  
6. §5 生成/确认 YAML + props  
7. §7 初始验证（冒烟）→ §8 首次发压  

---

## 0. 迁移时先改这些变量

| 变量 | 现网示例 | 说明 |
|------|----------|------|
| `N1` / `N2` / `N3` | `10.110.105.75` / `.76` / `.77` | 三节点 IP |
| `SSH_PORT` | `2233` | 数据库机 SSH |
| `SSH_USER` | `root` | 运维 SSH；部分进程用 `fengyouxu` 跑 |
| `DATA_USER` | `fengyouxu` | OB / YB / tiup 数据目录属主 |
| `BIN_ROOT` | `/data/fyx` | 二进制与配置 |
| `SSD_ROOT` | `/data/fyx/ssd` | 数据盘 |
| `HA_DIR` | `/data/fyx/habench` | inject/recover + `node.env.<db>` |
| `OB_PASSWORD` | （见现网 `node.env` / 保密） | OceanBase `root@sys` |

```bash
export N1=10.110.105.75 N2=10.110.105.76 N3=10.110.105.77
export SSH_PORT=2233 SSH_USER=root
export HA_DIR=/data/fyx/habench
# 仓库根目录（压测机）
export HAB_REPO=~/habench   # 或实际 clone 路径
cd "$HAB_REPO"
```

---

## 1. 压测机：依赖安装与编译

压测机 = 跑 `verify-kill-recover` / `runExperiment.sh` 的机器（可与库机分离）。

### 1.1 系统包（Ubuntu / Debian）

```bash
sudo apt update
sudo apt install -y \
  openjdk-11-jdk maven \
  postgresql-client mysql-client \
  openssh-client python3 \
  coreutils
```

| 包 / 命令 | 用途 |
|-----------|------|
| JDK 11+、`mvn` | 编译与运行 habench |
| `psql` | 冒烟探活 Kaiwu / CRDB / YB |
| `mysql` | 冒烟探活 TiDB / OceanBase |
| `ssh` / `scp` | 下发脚本、远程 inject/recover |
| `python3` | `install_bundle.py`、配置生成 |
| `timeout` | 冒烟脚本限制远程命令时长 |

检查：

```bash
command -v java mvn psql mysql python3 ssh scp timeout
java -version    # ≥ 11
```

### 1.2 拉取代码并编译

```bash
cd "$HAB_REPO"
mvn -Dskip.ui=true -DskipTests package
# 成功标志：
test -f target/habench.jar && test -x target/run/runExperiment.sh && echo OK
```

可选 UI（图表）：另开终端 `./target/run/runUIServer.sh`（非发压必需）。

### 1.3 JDBC props（`target/run/`）

实验 YAML 里的 `driver.propertiesFile` 指向这些文件（连接串可被 YAML `connections[]` 覆盖，但文件须存在）：

| 库 | 文件 | 说明 |
|----|------|------|
| KaiwuDB | `props.cluster.local` | 现网常用 |
| TiDB | `props.tidb.local` | 可从 `.example` 拷 |
| CRDB / YB | `props.postgresql.local` | PG-wire |
| OceanBase | **`props.oceanbase.local`** | 常缺：从 `.example` 拷并改账号 |

```bash
cd target/run
test -f props.oceanbase.local || cp props.oceanbase.local.example props.oceanbase.local
# 按需编辑 user/password；YAML connections 仍以生成配置为准
```

---

## 2. SSH 免密与网络（必须）

HA 脚本使用 `BatchMode=yes`，**不能交互输密码**。

### 2.1 公钥登录三台库机

```bash
test -f ~/.ssh/id_ed25519 || ssh-keygen -t ed25519 -N '' -f ~/.ssh/id_ed25519
for h in $N1 $N2 $N3; do
  ssh-copy-id -p "$SSH_PORT" "${SSH_USER}@$h"
done

# 必须无密码提示：
for h in $N1 $N2 $N3; do
  ssh -o BatchMode=yes -p "$SSH_PORT" "${SSH_USER}@$h" "echo OK $h"
done
```

### 2.2 网络注意（现网踩过）

| 现象 | 常见原因 |
|------|----------|
| 本机 → `$N1:2233` Connection refused，但 `$N2`→`$N1:2233` 通 | 中间 ACL 拒 **SSH**；同网段不受影响 |
| 本机 → DB 端口（4000/26267…）通，SSH 不通 | 只拦了 22/2233 |
| 冒烟中途突然 SSH 失败 | 短时间大量 ssh/scp 触发限流；优先用优化后的 `install_bundle`（每机 1 次 SSH） |

临时跳板（本机直连 75 SSH 被拒时）：

```bash
ssh -J "${SSH_USER}@${N2}:${SSH_PORT}" -p "$SSH_PORT" "${SSH_USER}@${N1}"
# ~/.ssh/config:
# Host 10.110.105.75
#   Port 2233
#   User root
#   ProxyJump root@10.110.105.76:2233
```

发压机最终应能**直连**三台 `:2233`（或给 `ssh`/`scp` 统一配 ProxyJump），否则 Chaos 远程 inject 会失败。

库机防火墙：放行 SQL/集群端口；现网 UFW 示例含 `2233` 与 `10.180.153.0/24`，以现场为准。

---

## 3. 库侧：集群就绪与连通性

五库集群安装步骤见 [lab-db-ops-runbook.md](lab-db-ops-runbook.md)。迁移当天至少确认：

### 3.1 拓扑 / 端口 / 账号

| 库 | SQL 端口 (N1/N2/N3) | 协议 | 用户 / 密码 | 默认库 |
|----|---------------------|------|-------------|--------|
| KaiwuDB | `26267` / `26268` / `26269` | PG | `root` / 空 | `defaultdb` |
| TiDB | `4000` / `4000` / `4000` | MySQL | `root` / 空 | `test` |
| OceanBase | `2881` / `2881` / `2881` | MySQL | `root@sys` / `${OB_PASSWORD}` | `test` |
| CockroachDB | `26367` / `26368` / `26369` | PG | `root` / 空 | `defaultdb` |
| Yugabyte | `5433` / `5433` / `5433` | PG | `yugabyte` / `yugabyte` | `yugabyte` |

其它端口（迁环境时一并放行）：Kaiwu HTTP/brpc；TiDB PD/TiKV；OB RPC/obshell；CRDB HTTP；YB master/tserver/UI。

### 3.2 连通性抽检（压测机执行）

```bash
PGPASSWORD= psql -h $N1 -p 26267 -U root -d defaultdb -c 'SELECT 1'
PGPASSWORD= psql -h $N1 -p 26367 -U root -d defaultdb -c 'SELECT 1'
PGPASSWORD=yugabyte psql -h $N1 -p 5433 -U yugabyte -d yugabyte -c 'SELECT 1'
mysql -h$N1 -P4000 -uroot -e 'SELECT 1'
mysql -h$N1 -P2881 -uroot@sys -p"$OB_PASSWORD" -e 'SELECT 1'
```

库机建议已装 **ChaosBlade**（`blade`）；没有则 inject 脚本回退 `pkill -9`。

**Yugabyte 必记：** 进程必须以 `fengyouxu` 启动；禁止 root 启（会污染 `/dev/shm/yb_shm-*` 与 tablet-meta 属主）。

---

## 4. 安装 HA 脚本与 `node.env.<db>`

### 4.1 远端布局

```text
${HA_DIR}/
  _common.sh
  <db>-inject.sh  <db>-recover.sh     # 五库齐全
  node.env.kaiwudb
  node.env.tidb
  node.env.oceanbase
  node.env.cockroachdb
  node.env.yugabyte
```

多库共机：只写 `node.env.<db>`，互不覆盖。脚本按文件名自动 `source` 对应 env。

### 4.2 生成 bundle（若仓库尚无或 IP 已变）

```bash
GEN=.cursor/skills/habench-generate-config/scripts/generate_experiment.py

# 示例：只刷 YB 的 node.env（五库都要时对每个 --db 跑一遍，或沿用 generated/ha-node-bundle）
python3 "$GEN" --db yugabyte --protocol pg --ha true --scene sysbench --duration 10m \
  --ssh-port "$SSH_PORT" \
  --endpoints "${N1}:5433,${N2}:5433,${N3}:5433" \
  --write-ha-node-bundle generated/ha-node-bundle/yugabyte \
  -o /tmp/yb-ha-smoke.yaml
```

生成器已为五库写出完整 `node.env`（含 YB 的 `HAB_ADVERTISE` / `HAB_BASE_DIR` / `HAB_SQL_PORT`，CRDB 的 `HAB_SQL_PORT` / `HAB_CRDB_START`）。  
**不要**留下仅一行注释的占位文件。

现网模板目录：`generated/ha-node-bundle/<db>/<host>/node.env`。

### 4.3 下发到库机（每台机仅 1 次 SSH）

```bash
python3 scripts/ha-node/install_bundle.py \
  --bundle generated/ha-node-bundle \
  --remote-dir "$HA_DIR" \
  --ssh-user "$SSH_USER" --ssh-port "$SSH_PORT"
# 预期：done: 3 host(s), …, 3 SSH session(s)
```

单库过滤：`--db yugabyte`；单机：`--host $N1`。

抽查：

```bash
ssh -p "$SSH_PORT" "$SSH_USER@$N1" \
  'grep -E "^(HAB_DB|HAB_SQL_PORT|HAB_ADVERTISE)=" '"$HA_DIR"'/node.env.yugabyte; ls '"$HA_DIR"'/*-inject.sh'
```

---

## 5. 实验 YAML 与对照套件

### 5.1 现成对照（推荐）

| 套件 | 路径 | 参数 |
|------|------|------|
| **2h / 500 QPS / 30min 故障** | `generated/compare/sysbench-ha-2h/` | `loadDurationSec=7200`，`targetTps=500`，`cycleIntervalSec=1800` |
| 旧 30m 套件 | `generated/compare/sysbench-ha-30m/` | 仍可用 |

YAML 要求：每个 `bladeTarget` 有 **`injectCommand` + `recoverCommand`**（五库均为 `node-process`）。

### 5.2 自行生成示例

```bash
python3 .cursor/skills/habench-generate-config/scripts/generate_experiment.py \
  --db kaiwudb --protocol pg \
  --endpoints "${N1}:26267,${N2}:26268,${N3}:26269" \
  --duration 2h --scene sysbench --ha true \
  --target-tps 500 --threads 32 --cycle-interval-sec 1800 \
  --ssh-port "$SSH_PORT" --ha-script-dir "$HA_DIR" \
  --write-ha-node-bundle generated/ha-node-bundle/kaiwudb \
  --name sysbench-kaiwudb-ha-2h-q500 \
  -o generated/compare/sysbench-ha-2h/sysbench-kaiwudb-ha-2h-q500.yaml
```

---

## 6. 各库启停速查（节点级）

下列在**库节点**执行。HA 故障注入走 **kill 进程**（`node-process`）；日常运维优先官方/systemd/脚本。

### 6.1 KaiwuDB

| 项 | 值 |
|----|-----|
| 二进制 | `${BIN_ROOT}/kaiwudb/kwbase` |
| HA | `kaiwudb-inject.sh` / `kaiwudb-recover.sh` + `node.env.kaiwudb` |

```bash
bash ${HA_DIR}/kaiwudb-recover.sh          # 启
pkill -9 -x kwbase || true                 # 停 / inject
# 空集群首次：./kwbase init --insecure --host=${N1}:26267
```

### 6.2 TiDB

| 项 | 值 |
|----|-----|
| systemd | `pd-2379` / `tikv-20160` / `tidb-4000` |
| HA | `tidb-inject.sh`（**tidb+tikv**）/ `tidb-recover.sh` |

```bash
# 整集群（管控机，fengyouxu + tiup）
sudo -u fengyouxu -H bash -lc 'export PATH=$HOME/.tiup/bin:$PATH; tiup cluster start fyx-tidb'
bash ${HA_DIR}/tidb-recover.sh             # 本机 tikv+tidb
bash ${HA_DIR}/tidb-inject.sh              # node-process
```

三节点健康：`scripts/ha-node/restore-tidb-cluster.sh`。

### 6.3 OceanBase

```bash
obd cluster start my_ob_cluster            # 整集群
bash ${HA_DIR}/oceanbase-recover.sh
bash ${HA_DIR}/oceanbase-inject.sh
```

### 6.4 CockroachDB

```bash
bash ${HA_DIR}/cockroachdb-recover.sh      # 调 HAB_CRDB_START（默认 start.sh）
pkill -9 -x cockroach || true
```

### 6.5 YugabyteDB

| 项 | 值 |
|----|-----|
| Home | `/data/fyx/yugabyte/yugabyte-2026.1.0.0` |
| base_dir | `/data/fyx/ssd/yugabyte/node{75,76,77}` |
| 用户 | **必须 `fengyouxu`** |

```bash
bash ${HA_DIR}/yugabyte-recover.sh         # 内部 runuser -u fengyouxu
bash ${HA_DIR}/yugabyte-inject.sh          # 先杀 yugabyted，再 tserver/master
```

踩坑：曾用 root 启过 → `rm -f /dev/shm/yb_shm-*` + `chown -R fengyouxu base_dir`；判断 YSQL 勿只看 `127.0.0.1:5433`。

---

## 7. 初始验证（迁移门禁）

耗时参考：**前置 1 分钟内**；五库 kill 冒烟约 **5～15 分钟**（OB/YB recover 慢时更长）。

### 7.1 检查清单

- [ ] `mvn package` 产物存在；`psql` / `mysql` 可用  
- [ ] 三台 `ssh -o BatchMode=yes -p $SSH_PORT` 成功  
- [ ] 五库 SQL `SELECT 1` 成功  
- [ ] `${HA_DIR}` 有五套 inject/recover + 完整 `node.env.*`（YB 含 `HAB_ADVERTISE`/`HAB_BASE_DIR`/`HAB_SQL_PORT`）  
- [ ] `target/run/props.*.local`（含 oceanbase）存在  
- [ ] 对照 YAML 每目标有 `injectCommand`  
- [ ] `verify-kill-recover --db all` → **ALL PASSED**  

### 7.2 一键冒烟

```bash
cd "$HAB_REPO"
# 若刚 install_bundle，可加 --skip-sync 加快
./scripts/ha-node/verify-kill-recover.sh --db all

# 单库 / 指定节点
./scripts/ha-node/verify-kill-recover.sh --db yugabyte --host $N2
```

期望每库：`kill → 连失败×2 → recover → 连成功`。  
任一库 FAIL：**不要**开长时发压；先修 recover / `node.env` / 进程属主。

### 7.3 故障类型确认

| 库 | kill 进程（node-process） |
|----|---------------------------|
| KaiwuDB | `kwbase` |
| TiDB | `tidb-server` + `tikv-server` |
| OceanBase | `observer` |
| CockroachDB | `cockroach` |
| Yugabyte | `yugabyted` + `yb-tserver` + `yb-master` |

---

## 8. 首次发压

```bash
# 标准入口：install → kill 冒烟 → runExperiment（冒烟失败则中止）
./scripts/ha-node/run-ha-experiment.sh \
  --db kaiwudb \
  --yaml generated/compare/sysbench-ha-2h/sysbench-kaiwudb-ha-2h-q500.yaml

# 或套件封装
./generated/compare/sysbench-ha-2h/run-one.sh kaiwudb
./generated/compare/sysbench-ha-2h/run-all.sh          # 五库顺序，约 10h+
./generated/compare/sysbench-ha-2h/run-from-tidb.sh    # 从 TiDB 起续跑
```

环境变量：`SKIP_PREFLIGHT=1` / `SKIP_INSTALL=1`（不推荐跳过冒烟）。

报告：实验结束后见 `generated/reports/` 或 UI `#/experiment`；HA 报告 skill：`habench-ha-report`。

---

## 9. 迁环境总清单（打印勾选）

- [ ] 三节点 IP / hostname / SSH 端口与**免密密钥**  
- [ ] 压测机：JDK11、Maven、psql、mysql、python3  
- [ ] `${BIN_ROOT}` / `${SSD_ROOT}` 磁盘与 `DATA_USER` 权限  
- [ ] 防火墙：SQL + 集群内部端口；压测机→库机 **2233**  
- [ ] 各库二进制已部署且 `SELECT 1` 通  
- [ ] 库机 `blade`（或接受 pkill 回退）  
- [ ] `generated/ha-node-bundle` 已按新 IP 生成；`install_bundle.py` 成功（3 SSH）  
- [ ] YAML `--endpoints` / `--ssh-port` / `--ha-script-dir` 与现场一致  
- [ ] props（含 oceanbase）就绪  
- [ ] `verify-kill-recover --db all` 全绿  
- [ ] YB：禁止 root 启；TiDB inject 必须含 tikv；OB 记清 `cluster_id` / 密码  

---

## 10. 仓库路径速查

| 内容 | 路径 |
|------|------|
| HA 脚本源 | `scripts/ha-node/` |
| 一键安装（每机 1 SSH） | `scripts/ha-node/install_bundle.py` |
| kill 冒烟 | `scripts/ha-node/verify-kill-recover.sh` |
| 发压入口 | `scripts/ha-node/run-ha-experiment.sh` |
| 现网 node.env | `generated/ha-node-bundle/` |
| 2h 对照套件 | `generated/compare/sysbench-ha-2h/` |
| 配置生成 | `.cursor/skills/habench-generate-config/` |
| 完整库安装运维 | `docs/lab-db-ops-runbook.md` |
| 本手册 | `docs/ha-db-start-stop-migration.md` |
