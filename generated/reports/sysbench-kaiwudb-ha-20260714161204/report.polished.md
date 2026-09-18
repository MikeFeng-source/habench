# KaiwuDB 高可用注入实验报告

> HABenchmark · `sysbench-kaiwudb-ha-20260714161204` · 2026-07-14

**状态：FAILED ❌** — 行数差分合计 ≠ 0（未达 0 数据丢失）

## 一句话结论

向随机数据节点注入进程 Kill 后服务可恢复，业务窗口约 12.14 分钟。校验阶段发现表级行数差分未全部归零，实验标记为 FAILED。后续需排查校验逻辑与注入后一致性收敛窗口。

## 关键指标

| 指标 | 结果 |
|------|------|
| 数据库 | KaiwuDB 2.1.0-enterprise |
| 场景 | sysbench oltp_read_write · 8 线程 · 60 表 × 10000 行 |
| 时长 | 20 分钟 |
| 故障注入 | 进程 Kill（随机数据节点） |
| RTO | **12.14 分钟** |
| RPO | **0 s（行差分合计 0）** |
| 峰值 TPS | 10952.73 |
| 恢复后稳态 TPS | 10300.63 |
| P95 延迟 | 5.37 ms |
| 数据校验 | **未通过** |

## TPS 曲线

![TPS](tps.png)

---

- **生成时间**：2026-07-14 19:30:47 +0800
- **UI**：[http://127.0.0.1:8080/#/experiment](http://127.0.0.1:8080/#/experiment)
- **实验 ID**：`sysbench-kaiwudb-ha-20260714161204`
- **驱动**：sysbench
- **阶段**：失败 (`FAILED`)
- **结论**：**失败**
- **说明**：sbtest1 expected=60818 actual=60823 delta=5; sbtest2 expected=60627 actual=60628 delta=1; total expected=242780 actual=242786 accountedInserts=191619 delta=6;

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

**启动（从 recover 解析）**：

```bash
./kwbase start --insecure --listen-addr=10.110.105.75:26267 --http-addr=10.110.105.75:8081 --store=./kwbase-data1 --join=10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269 --locality=region=n1 --brpc-addr=10.110.105.75:36357 --background >>kwbase-recover-26267.log 2>&1
```

**重启 / recoverCommand**：

```bash
bash -lc 'set -e; cd /data/fyx/kaiwudb; if pidof kwbase >/dev/null 2>&1 || pgrep -x kwbase >/dev/null 2>&1; then exit 0; fi; ./kwbase start --insecure --listen-addr=10.110.105.75:26267 --http-addr=10.110.105.75:8081 --store=./kwbase-data1 --join=10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269 --locality=region=n1 --brpc-addr=10.110.105.75:36357 --background >>kwbase-recover-26267.log 2>&1; for i in $(seq 1 30); do pidof kwbase >/dev/null 2>&1 && exit 0; pgrep -x kwbase >/dev/null 2>&1 && exit 0; sleep 1; done; echo recover_failed see kwbase-recover-26267.log >&2; exit 1'
```

### 节点 `10.110.105.76`

**启动（从 recover 解析）**：

```bash
./kwbase start --insecure --listen-addr=10.110.105.76:26268 --http-addr=10.110.105.76:8082 --store=./kwbase-data2 --join=10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269 --locality=region=n2 --brpc-addr=10.110.105.76:36357 --background >>kwbase-recover-26268.log 2>&1
```

**重启 / recoverCommand**：

```bash
bash -lc 'set -e; cd /data/fyx/kaiwudb; if pidof kwbase >/dev/null 2>&1 || pgrep -x kwbase >/dev/null 2>&1; then exit 0; fi; ./kwbase start --insecure --listen-addr=10.110.105.76:26268 --http-addr=10.110.105.76:8082 --store=./kwbase-data2 --join=10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269 --locality=region=n2 --brpc-addr=10.110.105.76:36357 --background >>kwbase-recover-26268.log 2>&1; for i in $(seq 1 30); do pidof kwbase >/dev/null 2>&1 && exit 0; pgrep -x kwbase >/dev/null 2>&1 && exit 0; sleep 1; done; echo recover_failed see kwbase-recover-26268.log >&2; exit 1'
```

### 节点 `10.110.105.77`

**启动（从 recover 解析）**：

```bash
./kwbase start --insecure --listen-addr=10.110.105.77:26269 --http-addr=10.110.105.77:8083 --store=./kwbase-data3 --join=10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269 --locality=region=n3 --brpc-addr=10.110.105.77:36357 --background >>kwbase-recover-26269.log 2>&1
```

**重启 / recoverCommand**：

```bash
bash -lc 'set -e; cd /data/fyx/kaiwudb; if pidof kwbase >/dev/null 2>&1 || pgrep -x kwbase >/dev/null 2>&1; then exit 0; fi; ./kwbase start --insecure --listen-addr=10.110.105.77:26269 --http-addr=10.110.105.77:8083 --store=./kwbase-data3 --join=10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269 --locality=region=n3 --brpc-addr=10.110.105.77:36357 --background >>kwbase-recover-26269.log 2>&1; for i in $(seq 1 30); do pidof kwbase >/dev/null 2>&1 && exit 0; pgrep -x kwbase >/dev/null 2>&1 && exit 0; sleep 1; done; echo recover_failed see kwbase-recover-26269.log >&2; exit 1'
```

## 4. 数据库节点硬件配置

| 主机 | CPU | 内存 | 磁盘 | 内核 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 28Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST; | Linux 6.8.0-86-generic x86_64 |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 11Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4000NM000A-2HZ; sdd 447.1G rota=0 LOGICAL; | Linux 6.8.0-107-generic x86_64 |
| 10.110.105.77 | 64C Intel(R) Xeon(R) Gold 5218 CPU @ 2.30GHz | 754Gi total / 11Gi used | sda 1.7T rota=0 INTEL; sdb 3.6T rota=1 ST4000NM000A-2HZ; sdc 447.1G rota=0 LOGICAL; | Linux 6.8.0-100-generic x86_64 |

<details><summary>采集原文</summary>

**10.110.105.75**

```
CPU_COUNT=96
MODEL=Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz
MEM=755Gi total / 28Gi used
DISK=sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST;
UNAME=Linux 6.8.0-86-generic x86_64
```

**10.110.105.76**

```
CPU_COUNT=96
MODEL=Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz
MEM=755Gi total / 11Gi used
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

| 指标 | 值 |
| --- | --- |
| 稳态 TPS | 186.3 |
| RTO | 12.14 min |
| 故障注入时刻 | 2026-07-14 16:18:35 +0800 |
| 业务恢复时刻 | 2026-07-14 16:30:43 +0800 |
| RPO（请求落差） | 191619 |
| RPO（数据行差绝对值） | 6 |
| 一致性校验 | 失败 |
| Insert HA 对账 | 是 |
| Chaos | 启用 |
| 驱动 Total Ops（快照） | 202666 |
| 驱动 Total errors（快照） | 24 |
| 驱动末次 TPS（快照） | 174.7 |
| 窗口 TPS 时序 | avg=156.4 min=0.8 max=205.0 (n=304) |

## 6. Chaos

| 项 | 值 |
| --- | --- |
| 模式 | chaosblade |
| 场景 | kill-db-process |
| 目标主机 | — |
| UID | b2f07f9798b6be07 |
| 已销毁 | 是 |
| 命令 | `[root@10.110.105.75] blade create process kill --process kwbase --signal 9` |
| 注入消息 | chaosblade uid=b2f07f9798b6be07 |
| 周期间隔 (s) | 240 |

## 7. Insert HA 对账

期望行数 = baseline + accounted_inserts；delta = actual − expected。

| 表 | Baseline | 记账 INSERT | 期望 | 实际 Post | Δ |
| --- | --- | --- | --- | --- | --- |
| sbtest1 | 12758 | 48060 | 60818 | 60823 | 5 |
| sbtest2 | 12805 | 47822 | 60627 | 60628 | 1 |
| sbtest3 | 12822 | 48004 | 60826 | 60826 | 0 |
| sbtest4 | 12776 | 47733 | 60509 | 60509 | 0 |

**校验消息**：sbtest1 expected=60818 actual=60823 delta=5; sbtest2 expected=60627 actual=60628 delta=1; total expected=242780 actual=242786 accountedInserts=191619 delta=6;

## 8. 实验时间线

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-07-14 16:12:04 +0800 | 已创建 | experiment created |
| 2026-07-14 16:12:04 +0800 | 准备中 | driver.prepare() |
| 2026-07-14 16:13:17 +0800 | 预热 | starting load + governor |
| 2026-07-14 16:14:17 +0800 | 稳态基线 | timed load steady window |
| 2026-07-14 16:14:17 +0800 | 稳态基线 | insert HA baseline snapshot + accounting reset |
| 2026-07-14 16:18:35 +0800 | 故障注入 | cycle 1: insert HA continuous load during fault (no pre-fault quiesce) |
| 2026-07-14 16:18:35 +0800 | 故障注入 | cycle 1: wait 240s, injecting |
| 2026-07-14 16:18:38 +0800 | 故障注入 | cycle 1 fault injected scenario=kill-db-process chaosblade uid=07a81f1022730d71 uid=07a81f1022730d71 host=root@10.110.105.76 |
| 2026-07-14 16:22:38 +0800 | 恢复中 | cycle 1: wait 240s, recovering |
| 2026-07-14 16:22:40 +0800 | 恢复中 | cycle 1 recovered |
| 2026-07-14 16:26:40 +0800 | 故障注入 | cycle 2: insert HA continuous load during fault (no pre-fault quiesce) |
| 2026-07-14 16:26:40 +0800 | 故障注入 | cycle 2: wait 240s, injecting |
| 2026-07-14 16:26:42 +0800 | 故障注入 | cycle 2 fault injected scenario=kill-db-process chaosblade uid=b2f07f9798b6be07 uid=b2f07f9798b6be07 host=root@10.110.105.75 |
| 2026-07-14 16:30:42 +0800 | 恢复中 | cycle 2: wait 240s, recovering |
| 2026-07-14 16:30:43 +0800 | 恢复中 | cycle 2 recovered |
| 2026-07-14 16:34:43 +0800 | 恢复后稳态 | chaos cycles complete (2 round(s)) |
| 2026-07-14 16:34:44 +0800 | 恢复后稳态 | insert HA final snapshot captured |
| 2026-07-14 16:34:44 +0800 | 一致性验证 | consistency + RPO/RTO |
| 2026-07-14 16:34:44 +0800 | 失败 | sbtest1 expected=60818 actual=60823 delta=5; sbtest2 expected=60627 actual=60628 delta=1; total expected=242780 actual=242786 accountedInserts=191619 delta=6; |

## 9. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：`http://127.0.0.1:8080`
- UI build：`0.1.0-SNAPSHOT built 2026-07-14T07:44:22Z`
- standalone_ui：`True`

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
