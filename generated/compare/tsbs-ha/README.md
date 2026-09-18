# TSBS 稳态 + 节点故障 HA（矩阵 B2）

**硬约束：** 仅时序库（KaiwuDB / TDengine）；`fault_type: node-process`。

| 文件 | 库 | 时长 | 说明 |
|------|-----|------|------|
| `tsbs-kaiwudb-ha-2h.yaml` | KaiwuDB | 2h | kill `kwbase` + recover；Accounting HA on `tsbs_benchmark.cpu` |
| `tsbs-tdengine-ha-2h.yaml` | TDengine | 2h | kill `taosd` + recover；verify on `benchmark.cpu`（行级 RPO 可能弱） |

公共参数：`warmingUpSec=120`、`loadDurationSec=7200`、`cycleIntervalSec=600`（约 ≥2 轮 kill）、`workers=4`、满速写、`collectHw=true`。

## 前置

```bash
# KaiwuDB HA 脚本
python3 scripts/ha-node/install_bundle.py \
  --bundle generated/ha-node-bundle/kaiwudb --ssh-port 2233

# TDengine HA 脚本（新建）
python3 scripts/ha-node/install_bundle.py \
  --bundle generated/ha-node-bundle/tdengine --ssh-port 2233
```

远端布局：`/data/fyx/habenchmark/tdengine-{inject,recover}.sh` + `node.env.tdengine`。

## 批跑

```bash
./scripts/lab/run-tsbs-ha-2h.sh
./scripts/lab/run-tsbs-ha-2h.sh --dry-run
./scripts/lab/run-tsbs-ha-2h.sh --db kaiwudb   # 只跑一库
```

建议先用 `./scripts/ha-node/verify-kill-recover.sh --db kaiwudb`（及 tdengine，若已支持）冒烟。

## RPO 口径

- **KaiwuDB**：Insert/Accounting HA 可用时报告业务 RTO + 缺失行 RPO + verify。
- **TDengine**：若行级对账不可靠，报告仍保留业务 RTO / 节点重启；结论中注明「仅业务恢复、无行级 RPO」。

## 单库

```bash
cd target/run
./runExperiment.sh ../../generated/compare/tsbs-ha/tsbs-kaiwudb-ha-2h.yaml
./runExperiment.sh ../../generated/compare/tsbs-ha/tsbs-tdengine-ha-2h.yaml
```
