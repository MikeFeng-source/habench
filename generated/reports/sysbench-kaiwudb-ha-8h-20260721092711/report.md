# HABenchmark HA 实验报告：sysbench-kaiwudb-ha-8h

- **生成时间**：2026-07-21 15:38:15 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-kaiwudb-ha-8h-20260721092711`
- **驱动**：sysbench
- **阶段**：失败 (`FAILED`)
- **结论**：**失败**
- **说明**：sysbench quiesce drain timeout after 5000ms

> **看图请打开同目录 [`report.html`](report.html)**（浏览器打开）。 Cursor / VS Code 的 Markdown 预览默认禁用 `data:` 图片，外链也常不渲染。

## 1. 发压时序图

![TPS 时序](./tps.png)

文件：[`tps.png`](./tps.png) · 竖虚线为 inject / recover。

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | KaiwuDB |
| 数据库版本 | KaiwuDB Version: V3.2.1-4-g22b241eeaf Build Time: 2026/06/24 01:43:06 Distribution: CCL Platform: linux amd64 (x86_64-linux-gnu) Go Version: go1.21.13 C Compiler: gcc 13.3.0 Build SHA-1: 22b241eeafdb2e4535650190a8dc34be403082e2 |
| 连接策略 | multi-host |
| JDBC URL | `jdbc:postgresql://10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269/defaultdb?sslmode=disable&loadBalanceHosts=true&targetServerType=any&connectTimeout=2&loginTimeout=2&socketTimeout=30` |

## 3. 启动 / 重启命令

### 节点 `10.110.105.75`

**重启 / recoverCommand**：

```bash
bash /data/fyx/habenchmark/kaiwudb-recover.sh
```

### 节点 `10.110.105.76`

**重启 / recoverCommand**：

```bash
bash /data/fyx/habenchmark/kaiwudb-recover.sh
```

### 节点 `10.110.105.77`

**重启 / recoverCommand**：

```bash
bash /data/fyx/habenchmark/kaiwudb-recover.sh
```

## 4. 数据库节点硬件配置

| 主机 | CPU | 内存 | 磁盘 | 内核 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 32Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST; | Linux 6.8.0-86-generic x86_64 |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 14Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4000NM000A-2HZ; sdd 447.1G rota=0 LOGICAL; | Linux 6.8.0-107-generic x86_64 |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 11Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGICAL; | Linux 6.8.0-100-generic x86_64 |

<details><summary>采集原文</summary>

**10.110.105.75**

```
CPU_COUNT=96
MODEL=Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz
MEM=755Gi total / 32Gi used
DISK=sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST;
UNAME=Linux 6.8.0-86-generic x86_64
```

**10.110.105.76**

```
CPU_COUNT=96
MODEL=Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz
MEM=755Gi total / 14Gi used
DISK=sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4000NM000A-2HZ; sdd 447.1G rota=0 LOGICAL;
UNAME=Linux 6.8.0-107-generic x86_64
```

**10.110.105.77**

```
CPU_COUNT=64
MODEL=Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz
MEM=754Gi total / 11Gi used
DISK=sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGICAL;
UNAME=Linux 6.8.0-100-generic x86_64
```

</details>

## 5. 关键指标

### 5.1 业务 RTO vs 节点重启

- **业务 RTO**：inject → 发压端 TPS 回到稳态带（最差一轮）。当前实现**不会**在 inject 后主动 soft-reconnect，需等 sticky 连接报错（可接近 `socketTimeout`），因此可能偏大、偏抖；**RTO=0 不代表没杀过机**（无 TPS 跌落或发压已挂时会出现）。
- **节点重启耗时**：`recoverCommand` 开始 → 进程/端口存活检查通过。与业务 RTO 独立；杀过机但业务 RTO=0 时仍应看此项。

| 指标 | 值 |
| --- | --- |
| 稳态 TPS | 153.9 |
| 业务 RTO（最差） | 3.59 min |
| 节点重启耗时（最差） | 2.2 s |
| 故障注入时刻 | 2026-07-21 10:00:11 +0800 |
| 业务恢复时刻 | 2026-07-21 10:03:47 +0800 |
| 各轮业务 RTO (ms) | 215623, 80933, 70521, 74925, 69253, 64614 |
| 各轮节点重启 (ms) | 2058, 1963, 1501, 2178, 2197, 1623 |

### 5.2 RPO / 对账

Insert/Accounting HA（**per-fault 窗口**）：每轮 inject 前开短窗口（baseline + 记账清零），节点恢复并 settle 后关窗对账；**RPO（缺失行）** = 各轮 `max(0, baseline+accounted − post)` 的**最差**；**accounted inserts** = 各轮短窗口记账之和（非整场发压）。避免整场数小时相对时间漂移。

| 指标 | 值 |
| --- | --- |
| RPO 窗口策略 | per-fault |
| RPO（缺失行 / 请求落差） | 0 |
| 行差绝对值 | 0 |
| Accounted inserts（客户端记账） | 0 |
| 各轮 RPO 缺失行 | 0, 0, 0, 0, 0 |
| 一致性校验 | — |
| Insert HA 对账 | 是 |
| Chaos | 启用 |

各轮 per-fault 对账明细：

| 轮次 | baseline | accounted | post | missing | absΔ |
| --- | --- | --- | --- | --- | --- |
| 1 | 336917 | 219756 | 556679 | 0 | 6 |
| 2 | 874163 | 310706 | 1184873 | 0 | 4 |
| 3 | 1475849 | 261264 | 1737113 | 0 | 0 |
| 4 | 2056569 | 324837 | 2381408 | 0 | 2 |
| 5 | 2654961 | 317181 | 2972144 | 0 | 2 |

### 5.3 发压侧快照

| 指标 | 值 |
| --- | --- |
| 驱动 Total Ops（快照） | 0 |
| 驱动 Total errors（快照） | 0 |
| 驱动末次 TPS（快照） | 0.0 |
| 窗口 TPS 时序 | avg=164.7 min=0.7 max=208.4 (n=3465) |

## 6. Chaos

| 项 | 值 |
| --- | --- |
| 模式 | chaosblade |
| 场景 | kill-db-process |
| 目标主机 | — |
| UID | e8f4518fd87eff1b |
| 已销毁 | 是 |
| 命令 | `[root@10.110.105.75] blade create process kill --process kwbase --signal 9` |
| 注入消息 | chaosblade uid=e8f4518fd87eff1b |
| 周期间隔 (s) | 1800 |

## 7. 实验时间线

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-07-21 09:27:11 +0800 | 已创建 | experiment created |
| 2026-07-21 09:27:11 +0800 | 准备中 | driver.prepare() |
| 2026-07-21 09:27:53 +0800 | 预热 | starting load + governor |
| 2026-07-21 09:29:53 +0800 | 稳态基线 | timed load steady window |
| 2026-07-21 09:29:53 +0800 | 稳态基线 | insert HA per-fault RPO (short window at each inject; skip full-run accounting) |
| 2026-07-21 09:30:11 +0800 | 稳态基线 | steady TPS baseline=153.9 |
| 2026-07-21 10:00:11 +0800 | 故障注入 | cycle 1: insert HA continuous load during fault (no pre-fault quiesce) |
| 2026-07-21 10:00:11 +0800 | 故障注入 | cycle 1: per-fault RPO window opened |
| 2026-07-21 10:00:11 +0800 | 故障注入 | cycle 1: wait 1800s, injecting |
| 2026-07-21 10:00:15 +0800 | 故障注入 | cycle 1 fault injected scenario=kill-db-process chaosblade uid=3f095f149daccad4 uid=3f095f149daccad4 host=root@10.110.105.76 |
| 2026-07-21 10:00:15 +0800 | 恢复中 | cycle 1: measuring failover RTO (TPS recovery) |
| 2026-07-21 10:03:47 +0800 | 恢复中 | cycle 1 failover RTO=215623ms (TPS recovered to steady band) |
| 2026-07-21 10:03:47 +0800 | 恢复中 | cycle 1: holding fault 1585s more (total 1800s down) before recover |
| 2026-07-21 10:30:11 +0800 | 恢复中 | cycle 1: recovering node after fault hold |
| 2026-07-21 10:30:13 +0800 | 恢复中 | cycle 1 node restart duration=2058ms (recover→live) |
| 2026-07-21 10:30:32 +0800 | 恢复中 | cycle 1 per-fault RPO missing=0 absDelta=6 accounted=219756 |
| 2026-07-21 11:00:32 +0800 | 故障注入 | cycle 2: insert HA continuous load during fault (no pre-fault quiesce) |
| 2026-07-21 11:00:33 +0800 | 故障注入 | cycle 2: per-fault RPO window opened |
| 2026-07-21 11:00:33 +0800 | 故障注入 | cycle 2: wait 1800s, injecting |
| 2026-07-21 11:00:36 +0800 | 故障注入 | cycle 2 fault injected scenario=kill-db-process chaosblade uid=4a8f05a58157ff01 uid=4a8f05a58157ff01 host=root@10.110.105.77 |
| 2026-07-21 11:00:36 +0800 | 恢复中 | cycle 2: measuring failover RTO (TPS recovery) |
| 2026-07-21 11:01:54 +0800 | 恢复中 | cycle 2 failover RTO=80933ms (TPS recovered to steady band) |
| 2026-07-21 11:01:54 +0800 | 恢复中 | cycle 2: holding fault 1720s more (total 1800s down) before recover |
| 2026-07-21 11:30:33 +0800 | 恢复中 | cycle 2: recovering node after fault hold |
| 2026-07-21 11:30:35 +0800 | 恢复中 | cycle 2 node restart duration=1963ms (recover→live) |
| 2026-07-21 11:30:51 +0800 | 恢复中 | cycle 2 per-fault RPO missing=0 absDelta=4 accounted=310706 |
| 2026-07-21 12:00:51 +0800 | 故障注入 | cycle 3: insert HA continuous load during fault (no pre-fault quiesce) |
| 2026-07-21 12:00:51 +0800 | 故障注入 | cycle 3: per-fault RPO window opened |
| 2026-07-21 12:00:51 +0800 | 故障注入 | cycle 3: wait 1800s, injecting |
| 2026-07-21 12:00:54 +0800 | 故障注入 | cycle 3 fault injected scenario=kill-db-process chaosblade uid=812f3bf50bc8cf91 uid=812f3bf50bc8cf91 host=root@10.110.105.75 |
| 2026-07-21 12:00:54 +0800 | 恢复中 | cycle 3: measuring failover RTO (TPS recovery) |
| 2026-07-21 12:02:02 +0800 | 恢复中 | cycle 3 failover RTO=70521ms (TPS recovered to steady band) |
| 2026-07-21 12:02:02 +0800 | 恢复中 | cycle 3: holding fault 1730s more (total 1800s down) before recover |
| 2026-07-21 12:30:51 +0800 | 恢复中 | cycle 3: recovering node after fault hold |
| 2026-07-21 12:30:53 +0800 | 恢复中 | cycle 3 node restart duration=1501ms (recover→live) |
| 2026-07-21 12:31:11 +0800 | 恢复中 | cycle 3 per-fault RPO missing=0 absDelta=0 accounted=261264 |
| 2026-07-21 13:01:11 +0800 | 故障注入 | cycle 4: insert HA continuous load during fault (no pre-fault quiesce) |
| 2026-07-21 13:01:11 +0800 | 故障注入 | cycle 4: per-fault RPO window opened |
| 2026-07-21 13:01:11 +0800 | 故障注入 | cycle 4: wait 1800s, injecting |
| 2026-07-21 13:01:14 +0800 | 故障注入 | cycle 4 fault injected scenario=kill-db-process chaosblade uid=5bdde58d4cce5862 uid=5bdde58d4cce5862 host=root@10.110.105.76 |
| 2026-07-21 13:01:14 +0800 | 恢复中 | cycle 4: measuring failover RTO (TPS recovery) |
| 2026-07-21 13:02:26 +0800 | 恢复中 | cycle 4 failover RTO=74925ms (TPS recovered to steady band) |
| 2026-07-21 13:02:26 +0800 | 恢复中 | cycle 4: holding fault 1726s more (total 1800s down) before recover |
| 2026-07-21 13:31:11 +0800 | 恢复中 | cycle 4: recovering node after fault hold |
| 2026-07-21 13:31:14 +0800 | 恢复中 | cycle 4 node restart duration=2178ms (recover→live) |
| 2026-07-21 13:31:32 +0800 | 恢复中 | cycle 4 per-fault RPO missing=0 absDelta=2 accounted=324837 |
| 2026-07-21 14:01:32 +0800 | 故障注入 | cycle 5: insert HA continuous load during fault (no pre-fault quiesce) |
| 2026-07-21 14:01:33 +0800 | 故障注入 | cycle 5: per-fault RPO window opened |
| 2026-07-21 14:01:33 +0800 | 故障注入 | cycle 5: wait 1800s, injecting |
| 2026-07-21 14:01:36 +0800 | 故障注入 | cycle 5 fault injected scenario=kill-db-process chaosblade uid=41b28eee32837fad uid=41b28eee32837fad host=root@10.110.105.77 |
| 2026-07-21 14:01:36 +0800 | 恢复中 | cycle 5: measuring failover RTO (TPS recovery) |
| 2026-07-21 14:02:42 +0800 | 恢复中 | cycle 5 failover RTO=69253ms (TPS recovered to steady band) |
| 2026-07-21 14:02:42 +0800 | 恢复中 | cycle 5: holding fault 1731s more (total 1800s down) before recover |
| 2026-07-21 14:31:33 +0800 | 恢复中 | cycle 5: recovering node after fault hold |
| 2026-07-21 14:31:35 +0800 | 恢复中 | cycle 5 node restart duration=2197ms (recover→live) |
| 2026-07-21 14:31:53 +0800 | 恢复中 | cycle 5 per-fault RPO missing=0 absDelta=2 accounted=317181 |
| 2026-07-21 15:01:53 +0800 | 故障注入 | cycle 6: insert HA continuous load during fault (no pre-fault quiesce) |
| 2026-07-21 15:01:55 +0800 | 故障注入 | cycle 6: per-fault RPO window opened |
| 2026-07-21 15:01:55 +0800 | 故障注入 | cycle 6: wait 1800s, injecting |
| 2026-07-21 15:01:57 +0800 | 故障注入 | cycle 6 fault injected scenario=kill-db-process chaosblade uid=e8f4518fd87eff1b uid=e8f4518fd87eff1b host=root@10.110.105.75 |
| 2026-07-21 15:01:57 +0800 | 恢复中 | cycle 6: measuring failover RTO (TPS recovery) |
| 2026-07-21 15:02:59 +0800 | 恢复中 | cycle 6 failover RTO=64614ms (TPS recovered to steady band) |
| 2026-07-21 15:02:59 +0800 | 恢复中 | cycle 6: holding fault 1736s more (total 1800s down) before recover |
| 2026-07-21 15:31:55 +0800 | 恢复中 | cycle 6: recovering node after fault hold |
| 2026-07-21 15:31:56 +0800 | 恢复中 | cycle 6 node restart duration=1623ms (recover→live) |
| 2026-07-21 15:32:17 +0800 | 失败 | sysbench quiesce drain timeout after 5000ms |

## 8. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- UI build：`0.1.0-SNAPSHOT built 2026-07-20T10:43:41Z`
- standalone_ui：`True`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
