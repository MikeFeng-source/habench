---
name: habench-ha-report
description: >-
  Pull habench Console experiment APIs from a UI URL (e.g. http://host:8080/#/experiment),
  build a Markdown/HTML HA test report with DB name/version, start/recover commands, node hardware,
  TPS chart, RTO/RPO, verify, timeline. Use when the user asks for HA experiment report,
  测试报告, experiment markdown, or paste a #/experiment Console link.
---

# habench HA 实验报告（UI → Markdown / HTML）

从 Console 拉取实验状态，生成含 **库信息 / 启停命令 / 硬件 / 发压时序图** 的报告。

本 skill 位于仓库 `.cursor/skills/habench-ha-report/`，克隆本项目即可使用（无需再拷到 `~/.cursor/skills`）。

## 何时使用

- 用户给出 `#/experiment` UI 并要测试报告
- 需要库名版本、recover 启动命令、节点硬件、TPS 曲线沉淀

## 工作流

```
- [ ] 1. 解析 UI 基址
- [ ] 2. GET /api/experiments/current（含 environment：JDBC + recover，需新 JAR 再跑实验）
- [ ] 3. 建议附带 --experiment-yaml（历史实验 / API 无 environment 时）
- [ ] 4. 可选 --meta / --collect-hw（库版本 + 硬件）
- [ ] 5. 拉 /api/ts/query 画 TPS PNG
- [ ] 6. generate_ha_report.py → report.md + report.html + tps.png
```

## 一键生成（推荐）

在仓库根目录执行：

```bash
python3 .cursor/skills/habench-ha-report/scripts/generate_ha_report.py \
  --ui-url 'http://127.0.0.1:8080/#/experiment' \
  --experiment-yaml generated/experiment-sysbench-kaiwudb-ha-10m.yaml \
  --collect-hw \
  --kwbase-home /data/fyx/kaiwudb
```

输出目录示例：

`generated/reports/<experiment_id>/report.html`（**推荐看图**：浏览器打开，内嵌 TPS）  
+ `report.md` + `tps.png`

> Cursor / VS Code Markdown 预览常不渲染相对路径或 `data:` 图片；看图请打开 `report.html`。

仅静态硬件（不 SSH）：

```bash
python3 .cursor/skills/habench-ha-report/scripts/generate_ha_report.py \
  --ui-url 'http://127.0.0.1:8080/#/experiment' \
  --experiment-yaml path/to/experiment.yaml \
  --meta .cursor/skills/habench-ha-report/report-meta.kaiwudb.example.yaml
```

## 报告章节

1. 文首：测试时间 + 生成时间 + 实验 ID
2. **测试场景说明**（一段话：测什么；表：类型 / 指标 / 时间 / 规模 / 故障）
3. 发压时序图（TPS + 注入/恢复竖线；HTML 内嵌）
4. 测试数据库（名称、版本、JDBC）+ 2.2 发压配置明细
5. 启动 / 重启命令（HA；各节点 `recoverCommand`）
6. 数据库节点硬件 / 主机资源 / 数据目录
7. 关键指标（吞吐或 RTO/RPO/校验）+ SQL 指标
8. Chaos / 时间线 / 附录

## Agent 职责

1. **必须跑本仓库脚本** `.cursor/skills/habench-ha-report/scripts/generate_ha_report.py`，不要手写 Markdown。
2. 历史实验若 API 无 `environment`，必须加 `--experiment-yaml`。
3. 硬件：优先 `--collect-hw`；不通则 `--meta` 手工表。
4. 回传 `report.html` / `report.md` 绝对路径 + 结论一两句；主动提醒用浏览器打开 HTML 看图。

## 依赖

- Python3、`pyyaml`、`matplotlib`（画图）
- `--collect-hw`：本机 `ssh` 可免密登录各节点（YAML 内 `sshPort`/`sshUser`）

详见 [reference.md](reference.md)、[examples.md](examples.md)。
