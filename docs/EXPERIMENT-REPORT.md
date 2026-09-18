# 实验结束后自动生成报告

测试跑完（`COMPLETED`）后，默认调用
`.cursor/skills/habench-ha-report/scripts/generate_ha_report.py`，
在仓库下写出：

```text
generated/reports/<experimentId>/report.html   # 推荐浏览器打开看图
generated/reports/<experimentId>/report.md
generated/reports/<experimentId>/current.json  # 富状态快照
generated/reports/<experimentId>/host_metrics/ # 可选：远端主机资源 CSV
generated/reports/<experimentId>/datadir_size.json  # 可选：目录占用 / 压缩比
```

失败不阻断实验结论（脚本异常只打 WARN）。

## YAML 配置

```yaml
experiment:
  report:
    enabled: true          # 默认 true：完成后自动出报告
    collectHw: true        # 默认开启；SSH 采集节点硬件 / DB 版本（静态快照）
    collectHostMetrics: true   # 默认开启；上传采样脚本，远端本地落盘，结束后取回
    hostSampleIntervalSec: 10
    # logicalDataBytes: 0  # 可选；压缩比 = logical / 目录 after
    # dataPaths: []        # 覆盖 db-capabilities.data_paths_hint
    onFailed: false        # true 时 FAILED 也出报告
    uiUrl: ""              # 空则 HABENCH_UI_URL 或 http://127.0.0.1:8080
    outDir: ""             # 空则 generated/reports/<experimentId>
    script: ""             # 空则自动定位 generate_ha_report.py
    python: python3
    timeoutSec: 300
    benchmarkLog: ""       # 空则使用 ./benchmark.log（cwd=target/run）
    noChart: false
    noHtml: false
    kwbaseHome: /data/fyx/kaiwudb
```

完整示例：[`../src/main/resources/profiles/experiment-report.example.yaml`](../src/main/resources/profiles/experiment-report.example.yaml)。

`habench-generate-config` 生成的 YAML 会默认带上 `report.enabled: true`。

## 主机资源与目录占用（`collectHostMetrics`）

**不在压测中反复 SSH。** 流程：

1. `prepare()` 完成后：scp 上传 [`scripts/ha-node/host_metrics_collector.sh`](../scripts/ha-node/host_metrics_collector.sh)，远端 `nohup` 启动，并 `du` 记**初始目录**（recreateSchema drop 之后）
2. 压测中：节点本地写 `metrics.csv`（CPU / 内存 / 磁盘 IO）
3. 结束后：stop（再 `du` 结束目录）+ 取回；积分磁盘写入 IO 为**原始数据**
4. 报告：主机曲线（Disk IO 自动换算 KB/MB/GB/s）+ 压缩比

**压缩比口径**：仅 **纯 insert** 场景计算：`原始数据(磁盘写入 IO) ÷ (结束目录 − 初始目录)`；目录未增长时不计算。mixed / 非 insert 场景只报告目录占用。可选用 `report.logicalDataBytes` 覆盖原始数据。

依赖：与 Chaos 相同的免密 SSH（实验室常见 `root` + 端口 `2233`）；数据路径默认来自 `config/db-capabilities.yaml` → `disk_compression.data_paths_hint`。

## 全局开关（覆盖 YAML）

| 方式 | 关闭自动报告 | 打开采集硬件 | 打开主机资源采样 |
|------|--------------|--------------|------------------|
| 环境变量 | `HABENCH_REPORT_ENABLED=0` | `HABENCH_REPORT_COLLECT_HW=1` | `HABENCH_REPORT_COLLECT_HOST_METRICS=1` |
| JVM 属性 | `-Dhabench.report.enabled=false` | `-Dhabench.report.collectHw=true` | `-Dhabench.report.collectHostMetrics=true` |

## 依赖

- 本机 `python3`，以及脚本依赖（`pyyaml`、`matplotlib`）
- 仓库内 skill 脚本路径存在；或设置 `report.script` / `-Dhabench.report.script=...`
- 有 Console 时优先走 `--ui-url` 拉 TPS/SQL 曲线；否则用 `--from-json` + `benchmark.log`
- `collectHostMetrics`：本机 `ssh`/`scp` 可免密登录各节点

手工补生成仍可用：

```bash
python3 .cursor/skills/habench-ha-report/scripts/generate_ha_report.py \
  --ui-url 'http://127.0.0.1:8080/#/experiment' \
  --experiment-yaml path/to/experiment.yaml \
  --collect-hw
```

（主机资源图来自报告目录下已取回的 `host_metrics/`，无需额外开关。）
