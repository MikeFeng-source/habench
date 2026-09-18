# Sysbench HA 2h @3000 TPS — C1 高压档

- **fault_type:** `node-process`
- **负载:** mixed OLTP — insert 50 / pointSelect 30 / delete 10 / indexUpdate 10
- **限速:** 3000 TPS，`threads: 96`，`tableSize: 100000`
- **时长:** 2h / 库；`cycleIntervalSec: 1800`，`faultDurationSec: 300`，`cycleCount: 3`
- **verify / snapshot:** 关

```bash
./generated/compare/sysbench-ha-2h-q3000/run-all.sh
./generated/compare/sysbench-ha-2h-q3000/run-one.sh tidb
```
