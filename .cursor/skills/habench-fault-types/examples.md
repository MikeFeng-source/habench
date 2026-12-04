# 故障类型对话示例

## 例 1：用户要「断电」

用户：TiDB HA 要模拟断电。

Agent：

1. 选定 `fault_type: power-off`（硬件重启），不是只停 tidb-server。
2. 确认 IPMI/reboot 方案与恢复路径。
3. 生成 YAML 头注释写明 `power-off`；前置三 TiKV 健康。

## 例 2：用户说「节点故障」

用户：对 OceanBase 做节点故障，杀一台。

Agent：

1. 选定 `fault_type: node-process`。
2. inject 停该机本库全部相关进程（`oceanbase-inject.sh`）。
3. 配 `recoverCommand`；勿与 `power-off` 混淆。

## 例 3：用户说「网络超时」

用户：机器之间网络超时。

Agent：

1. 选定 `fault_type: network`。
2. ChaosBlade network delay/loss，指定网卡与对端。
3. 可逆故障，强调 destroy；RTO 可能为 0（看延迟指标）。

## 例 4：歧义

用户：做一下故障注入。

Agent：先列四类并请用户选 ID，再生成配置。
