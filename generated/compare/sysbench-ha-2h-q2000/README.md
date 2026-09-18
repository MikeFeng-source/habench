# Sysbench HA 2h @2000 TPS — C1 高压档

- **fault_type:** `node-process`
- **负载:** mixed OLTP — insert 50 / pointSelect 30 / delete 10 / indexUpdate 10
- **限速:** 2000 TPS，`threads: 64`，`tableSize: 100000`
- **时长:** 2h / 库；约每 30 分钟一轮（`cycleIntervalSec: 1800`），故障保持 5 分钟（`faultDurationSec: 300`），`cycleCount: 3`
- **verify / snapshot:** 关（不对账）

同系列：`../sysbench-ha-2h-q3000`、`../sysbench-ha-2h-q5000`；统一入口 `../../../scripts/lab/run-sysbench-ha-2h-high.sh`。

## 运行

```bash
./scripts/ha-node/verify-kill-recover.sh --db all
./generated/compare/sysbench-ha-2h-q2000/run-all.sh
./generated/compare/sysbench-ha-2h-q2000/run-one.sh tidb
```
