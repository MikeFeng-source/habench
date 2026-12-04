---
name: habench-fault-types
description: >-
  Canonical habench fault-injection taxonomy (节点故障 / 网络延迟 /
  磁盘延迟 / 节点断电) and how to map each type to ChaosBlade, ha-node scripts,
  and experiment YAML. Use when the user discusses HA 故障类型, 故障注入模型,
  断电, 杀进程, 网络延迟, 磁盘延迟, ChaosBlade scenario, or inject/recover design.
---

# habench 故障类型定义

生成 / 修改 HA 压测配置、inject/recover 脚本、评估 RTO 曲线时，**必须先选定下列之一**，并在回复与 YAML 注释中写明类型 ID。禁止把「只停 SQL」说成「节点断电」。

## 标准故障类型（原文固化）

1. **节点故障**：某台机器的该数据库所有进程全部故障
2. **网路故障/延迟**：机器和机器间出现网络超时
3. **磁盘故障/延迟**：当前机器的磁盘出现延迟
4. **节点断电**：硬件重启

| ID | 中文名 | 含义（同上） | 典型可逆？ | 默认恢复 |
| --- | --- | --- | --- | --- |
| `node-process` | 节点故障 | 该机上**本库全部进程**挂掉（进程级，非整机 OS） | 否（需拉起） | `recoverCommand` / 厂商 start 脚本 |
| `network` | 网路故障/延迟 | **机–机**网络超时 / 丢包 / 延迟 | 是（blade destroy） | ChaosBlade destroy 或到期 |
| `disk` | 磁盘故障/延迟 | **本机**磁盘 IO 延迟（或故障） | 视 blade 能力 | destroy / 卸载 delay |
| `power-off` | 节点断电 | **硬件重启**（整机不可用，含 OS 与全部进程） | 否 | 上电 / IPMI / `reboot` 后服务自启或 recover |

别名：`网络` ≡ `网路`；`杀进程/杀库进程` → `node-process`；`断电/掉电/整机宕机` → `power-off`（**不是** `node-process`）。

## 选型规则（Agent）

1. 用户未指定类型时：**先问**选哪一种；不要默认。
2. 用户说「类似断电」→ **`power-off`**，不得用「只停 tidb-server」冒充。
3. 用户说「节点故障」且未提断电 → **`node-process`**（该机该库**所有相关进程**）。
4. TiDB 等存算分离：
   - `node-process`：同机 `tidb-server` **+** `tikv-server`（及同机本库其它进程，如需要）
   - `power-off`：整机重启 / 掉电；比 `node-process` 更重（OS 也没了）
5. 单节点库（如单机 MySQL）做 `node-process`/`power-off` 时，提醒业务会中断，HA 对比无多节点集群。
6. 注入前检查：分布式库做 `node-process` / `power-off` 时，**其余副本必须健康**（例：TiDB 三 TiKV Up），否则测的是「丢多数派」而非单点故障。

## 与 Habench 实现映射

详见 [reference.md](reference.md)。摘要：

| ID | Chaos / 脚本 | YAML 要点 |
| --- | --- | --- |
| `node-process` | `injectCommand` 停本库全部进程；或 blade `process kill` 覆盖全部相关进程名 | `chaos.mode=chaosblade`，不可逆 → 必配 `recoverCommand` |
| `network` | blade `network delay` / `loss` / `drop`（指定网卡与对端） | 可逆；`autoDestroy`/`destroy`；目标为机间路径 |
| `disk` | blade 磁盘 delay（或实验室 `tc`/`dm-delay` 方案） | 作用本机数据盘路径；需写明盘符/挂载点 |
| `power-off` | IPMI/BMC 掉电、`reboot`，或等价「整机不可达」 | 恢复=上电后进程存活；RTO 含开机时间 |

实验室当前默认 HA（杀单进程 + recover）≈ **弱化版 `node-process`**；TiDB 仅停 SQL **不符合**本 taxonomy 任一标准类型，禁止再作为默认「节点故障/断电」交付。

## 报告解读

- **业务 RTO**：TPS 跌破再恢复；限速过低时可能 **RTO=0**（注入仍发生）。
- **节点重启耗时**：`recover`/`上电` → 进程或端口存活；`power-off` 通常远大于 `node-process`。
- RTO=0 且时间线有 inject：**不能**解读为「未注入」。

## 与配置生成协作

生成 YAML 时：

1. 读本 skill → 确认故障 ID。
2. 再读并执行 `habench-generate-config`（`--ha true` + 对应 inject/recover）。
3. 在 YAML 头注释写：`# fault_type: <id>`。

## 更多

- 每库进程清单与 ChaosBlade 参数：[reference.md](reference.md)
- 对话示例：[examples.md](examples.md)
