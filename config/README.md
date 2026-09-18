# 数据库能力注册表（db-capabilities）

单一真源：[db-capabilities.yaml](db-capabilities.yaml)。

新增数据库时，在 YAML 的 `databases:` 下增加条目，并明确：

| 字段 | 含义 | 约束 |
|------|------|------|
| `topology` | `distributed` / `standalone` | **仅 distributed 可 `ha: true`** |
| `models` | `relational` / `timeseries` / `other`（可多选） | 决定可跑场景 |
| `scenes` | 允许的场景白名单 | 须与 `scene_rules` + `models` 一致 |
| `transactions.enabled` | 是否支持事务 | **仅 relational 可启用**；对应 Jepsen/事务验证 |
| `transactions.isolation_levels` | 隔离级别列表 | `enabled: true` 时必填 |
| `ha` | 是否进入正式 HA | 必须与 `topology: distributed` 一致 |
| `tsbs_formal` | 是否进入 TSBS 正式对比 | 必须含 `timeseries` |
| `tsbs_impl` | 是否有实现级 Loader | 可用 `--allow-impl-tsbs` 冒烟 |
| `tsbs_target` | Loader target 字符串 | 无 Loader 时留空 |
| `disk_compression` | 磁盘压缩对比元数据 | 任意库可进正式对比；见下 |

**任意库**均可做：稳定性测试、一致性验证（插入会计/RPO，**不是** Jepsen）、**磁盘压缩对比**。

### `disk_compression`（每库必填）

| 子字段 | 含义 |
|--------|------|
| `supported` | 产品是否提供存储压缩能力 |
| `algorithms` | 常见/可配算法（文档用途，可后续校准） |
| `formal_compare` | 是否进入正式磁盘压缩对比矩阵（默认均 `true`） |
| `data_paths_hint` | 实验室数据目录提示，供占用采集脚本使用 |
| `notes` | 测量注意点 |

对比口径：同一业务场景、同一数据规模加载后，采集数据目录字节占用（及可选「开/关压缩」对照），生成跨库压缩比报告。**与 HA 的 `disk` 故障注入（磁盘延迟）无关。**

## 校验

```bash
python3 scripts/lib/db_capabilities.py validate
python3 scripts/lib/db_capabilities.py policy
python3 scripts/lib/db_capabilities.py list --ha
python3 scripts/lib/db_capabilities.py list --tsbs-formal
python3 scripts/lib/db_capabilities.py check --db tdengine --scene sysbench   # REJECT
python3 scripts/lib/db_capabilities.py check --db postgresql --scene sysbench --ha  # REJECT
python3 scripts/lib/db_capabilities.py check --db kaiwudb --scene tsbs --ha --goal disk_compression  # ALLOW
```

配置生成（`habench-generate-config`）与 Java 预检会读取本文件并硬拒绝违规组合。
