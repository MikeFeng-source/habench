# HABenchmark HA 实验报告：tsbs-write-kaiwudb-10m

- **生成时间**：2026-07-16 11:25:48 +0800
- **UI**：[/#/experiment](/#/experiment)
- **实验 ID**：`tsbs-write-kaiwudb-10m-20260716111038`
- **驱动**：—
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**通过**
- **说明**：实验完成且一致性校验通过（或未启用严格校验）。

> **看图请打开同目录 [`report.html`](report.html)**（浏览器打开）。 Cursor / VS Code 的 Markdown 预览默认禁用 `data:` 图片，外链也常不渲染。

## 1. 发压时序图

![TPS 时序](./tps.png)

文件：[`tps.png`](./tps.png) · 竖虚线为 inject / recover。

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | KaiwuDB |
| 数据库版本 | V3.2.1-4-g22b241eeaf |
| 连接策略 | multi-host |
| JDBC URL | `jdbc:postgresql://10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269/defaultdb?sslmode=disable&loadBalanceHosts=true&targetServerType=any&connectTimeout=2&loginTimeout=2&socketTimeout=30` |

## 3. 启动 / 重启命令

未在实验配置 / API `environment.chaos` 中找到 recoverCommand。
请用 `--experiment-yaml` 传入实验 YAML，或升级 UI/JAR 以发布 `environment` 字段。

## 4. 数据库节点硬件配置

| 主机 | CPU | 内存 | 磁盘 | 内核 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 31Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST; | Linux 6.8.0-86-generic x86_64 |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 13Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4000NM000A-2HZ; sdd 447.1G rota=0 LOGICAL; | Linux 6.8.0-107-generic x86_64 |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 10Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGICAL; | Linux 6.8.0-100-generic x86_64 |

<details><summary>采集原文</summary>

**10.110.105.75**

```
CPU_COUNT=96
MODEL=Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz
MEM=755Gi total / 31Gi used
DISK=sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST;
UNAME=Linux 6.8.0-86-generic x86_64
```

**10.110.105.76**

```
CPU_COUNT=96
MODEL=Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz
MEM=755Gi total / 13Gi used
DISK=sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4000NM000A-2HZ; sdd 447.1G rota=0 LOGICAL;
UNAME=Linux 6.8.0-107-generic x86_64
```

**10.110.105.77**

```
CPU_COUNT=64
MODEL=Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz
MEM=754Gi total / 10Gi used
DISK=sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGICAL;
UNAME=Linux 6.8.0-100-generic x86_64
```

</details>

## 5. 关键指标

| 指标 | 值 |
| --- | --- |
| 稳态 TPS | 285.7 |
| RTO | 0 ms |
| 故障注入时刻 | 2026-07-16 11:20:56 +0800 |
| 业务恢复时刻 | 2026-07-16 11:20:56 +0800 |
| RPO（请求落差） | 0 |
| RPO（数据行差绝对值） | 0 |
| 一致性校验 | 通过 |
| Insert HA 对账 | 否 |
| Chaos | 关闭 |
| 窗口 TPS 时序 | avg=285.7 min=285.7 max=285.7 (n=36) |

## 6. Chaos

| 项 | 值 |
| --- | --- |
| 模式 | noop |
| 场景 | noop |
| 目标主机 | — |
| UID | — |
| 已销毁 | 是 |
| 命令 | `noop` |
| 注入消息 | — |
| 周期间隔 (s) | — |

## 7. 实验时间线

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-07-16 11:10:38 +0800 | 已创建 | experiment created |
| 2026-07-16 11:10:38 +0800 | 准备中 | driver.prepare() |
| 2026-07-16 11:10:38 +0800 | 预热 | starting load + governor |
| 2026-07-16 11:10:38 +0800 | 稳态基线 | baseline window |
| 2026-07-16 11:20:56 +0800 | 故障注入 | chaos inject |
| 2026-07-16 11:20:56 +0800 | 故障注入 | fault injected scenario=noop |
| 2026-07-16 11:20:56 +0800 | 业务跌落 | observing degradation |
| 2026-07-16 11:20:56 +0800 | 业务跌落 | monitoring tpm drop |
| 2026-07-16 11:20:56 +0800 | 恢复中 | awaiting recovery |
| 2026-07-16 11:20:56 +0800 | 恢复中 | noop synthetic recovery (rtoMs=0) |
| 2026-07-16 11:20:56 +0800 | 恢复中 | chaos experiment destroyed after recovery |
| 2026-07-16 11:20:56 +0800 | 恢复后稳态 | post-recovery steady window |
| 2026-07-16 11:21:26 +0800 | 一致性验证 | consistency + RPO/RTO |
| 2026-07-16 11:21:26 +0800 | 已完成 | experiment completed |

## 8. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：``

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
