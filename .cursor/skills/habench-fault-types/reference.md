# 故障类型 → 实现参考

## 1. `node-process`（节点故障）

**定义**：某台机器的该数据库所有进程全部故障。

### 进程清单（实验室常见部署）

| `--db` | 单机上应全部停掉的进程 / unit（示例） |
| --- | --- |
| `kaiwudb` | `kwbase` |
| `tidb` | `tidb-server`（`tidb-4000`）+ `tikv-server`（`tikv-20160`）；同机若跑本集群 `pd-server` 且用户要求「该库全部进程」则一并停 |
| `oceanbase` | `observer`（及节点上 OB 相关托管进程，以 `oceanbase-inject.sh` 为准） |
| `cockroachdb` | `cockroach` |
| `yugabyte` | `yb-tserver` + 同机 `yb-master`（若存在）；或整节点 `yugabyted` 托管树 |
| `mysql` / `postgresql` | `mysqld` / `postgres`（单机无 HA 业务中断） |

### 推荐实现

- **优先**：`scripts/ha-node/<db>-inject.sh` 停齐上表进程；`recoverCommand` 对应用 start/systemctl。
- TiDB：`HAB_INJECT_TIKV=1`（与 SQL 同停）；禁止默认 `HAB_INJECT_TIKV=0` 当作本类型。
- ChaosBlade 备选：对每个进程名 `blade create process kill --process <name> --signal 9`（多进程需多次或包装脚本）。

### 前置

- 集群副本数足够（如 RF=3 只打一台）。
- inject 前健康检查（TiDB：三 TiKV `Up`）。

---

## 2. `network`（网路故障/延迟）

**定义**：机器和机器间出现网络超时。

### 推荐实现

ChaosBlade（可逆），示例语义：

```text
blade create network delay --interface <nic> --time <ms> --offset <ms> --local-port / --remote-port ...
blade create network loss --interface <nic> --percent <n> ...
```

- 目标：**节点 A ↔ 节点 B**（或 A ↔ 客户端），不是「本机 loopback 自虐」 unless 用户明确。
- 实验室 SSH：`root@host -p 2233`；`blade` 需在目标机可用。
- YAML：`chaos.mode=chaosblade`，scenario 用 network-*；恢复靠 destroy，一般**不**靠 DB recover 脚本。

### 报告注意

延迟类可能不掉到 degrade 阈值（尤其限速很低时）→ RTO=0；应看延迟/错误率与 blade 时间线。

---

## 3. `disk`（磁盘故障/延迟）

**定义**：当前机器的磁盘出现延迟。

### 推荐实现

- ChaosBlade disk delay（版本/权限以现场 blade 为准），作用于**数据盘**挂载点（如 `/data/fyx/ssd/...`）。
- 若 blade 不可用：记录缺口，与用户确认是否用 `dm-delay` / 厂商工具；禁止 silently 改成杀进程。

### 前置

- 写明：主机、盘符/挂载点、延迟 ms、作用路径（store / redo / WAL）。

---

## 4. `power-off`（节点断电）

**定义**：硬件重启。

### 与 `node-process` 的区别

| | `node-process` | `power-off` |
| --- | --- | --- |
| OS | 仍运行 | 重启 / 掉电 |
| 恢复 | 拉起 DB 进程即可 | 上电 + 服务自启或人工 start |
| 模拟 | kill/systemctl stop 本库进程 | IPMI power cycle、`reboot`、拔电 |

### 推荐实现（实验室）

1. **优先**：BMC/IPMI power cycle（若已部署）。
2. **次选**：`ssh ... reboot`（有序重启，弱于真掉电，但可接受为「硬件重启」近似）。
3. recover：等待 SSH/端口恢复 → 确认本库进程；必要时跑 `*-recover.sh` / `restore-*-cluster.sh`。

禁止：仅 `systemctl stop tidb` 或仅 kill 单进程后称为 `power-off`。

---

## 配置注释模板

```yaml
# fault_type: node-process   # or network | disk | power-off
# fault_target: 10.110.105.75
# fault_notes: TiDB stop tidb-4000 + tikv-20160; RF=3
```

## 与现有脚本对照（仓库）

| 脚本 | 更接近 |
| --- | --- |
| `tidb-inject.sh` + `HAB_INJECT_TIKV=1` | `node-process` |
| `tidb-inject.sh` + `HAB_INJECT_TIKV=0` | **非标准**（仅 SQL）— 勿当作 1/4 |
| `oceanbase-inject.sh` / kaiwudb blade kill | `node-process`（核对是否「全部」进程） |
| ChaosBlade `network delay/loss` | `network` |
| ChaosBlade disk / 自定义 IO delay | `disk` |
| IPMI / reboot | `power-off` |
