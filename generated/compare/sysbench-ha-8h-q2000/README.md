# Sysbench HA 8h @2000 TPS — 稳定性 + 高可用（5 分布式库）

- **fault_type:** `node-process`（杀该机本库全部进程 + recover）
- **目标:** 稳定性 + HA（TPS / RTO / 故障周期），**不对账、不开一致性 verify**
- **负载:** mixed OLTP — insert 50 / pointSelect 30 / delete 10 / indexUpdate 10
- **限速:** 2000 TPS，`threads: 64`，`tableSize: 100000`（降低小表锁竞争）
- **时长:** 8h / 库；约每小时注入一次（`cycleIntervalSec: 3600`），故障保持约 5 分钟（`faultDurationSec: 300`）后 recover

## 运行

```bash
# 发压前冒烟（约 10–20 分钟）
./scripts/ha-node/verify-kill-recover.sh --db all

# 五库串行（约 40h+）
./generated/compare/sysbench-ha-8h-q2000/run-all.sh

# 单库
./generated/compare/sysbench-ha-8h-q2000/run-one.sh tidb
```
