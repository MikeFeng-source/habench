# Welcome to habench

habench：面向 JDBC 库的 **多场景发压 + HA 校验** 工具。YAML 编排持续负载
（及可选故障），从压力端给出吞吐 / 错误 / RTO / RPO，并用嵌入式 Jetty + React UI
观察与配置实验。

## Capabilities

- **Workloads**: TPC-C, Sysbench-like JDBC OLTP, TSBS write + smoke query
- **Topology**: one or many JDBC endpoints (`connections[]`)
- **Experiments**: YAML profiles orchestrated by `ExperimentOrchestrator`
- **Chaos**: Docker, ChaosBlade, command, or noop
- **Metrics**: In-process time series store; CLI experiments ingest into UI
- **UI**: `#/monitor` (lookback time range), `#/experiment` (timeline-bound HA
  charts), `#/experiment/config`, `#/statements`

Load is started only through experiments (`runExperiment.sh` or the experiment
config UI) — not via standalone TPC-C shell scripts.

## Start here

1. [Building](BUILDING.md)
2. [Architecture](ARCHITECTURE.md)
3. [Test plan（功能 / 准确性 / 稳定性 / 故障注入）](habench-test-plan.md)
4. [工具能力评估与完善计划](TOOLING-CAPABILITY-ROADMAP.md)（数据库 × 场景 × 测试目标矩阵 / 缺口 / P0–P3）
5. [数据库能力注册表](../config/README.md)（`db-capabilities.yaml`：模型 / 分布式 / HA / TSBS / 事务硬约束）
6. [Platform hardening design](habench-platform-hardening-design.md)（设计文档）
7. [Platform functional spec](habench-platform-spec.md)（功能规格书）
8. [Lab DB ops runbook](lab-db-ops-runbook.md)（各库安装部署启停）
9. [HA 五库迁移手册](ha-db-start-stop-migration.md)（压测机安装 / SSH / HA 脚本 / 冒烟验证 / 启停 / 迁环境清单）
10. [Auto experiment report](EXPERIMENT-REPORT.md)（测试结束后自动生成 HTML/MD 报告）
11. [JDBC properties](PROPERTIES.md) (for `driver.propertiesFile`)
12. [Licensing](LICENSING.md) (Apache 2.0 + TPC-C driver license notes)
13. [Releasing](RELEASING.md) (tags / GitHub Release assets)

Project overview: repository [README](../README.md).

Historical Flask install guides live under
[archive/upstream-flask/](archive/upstream-flask/README.md) (not for current UI).
