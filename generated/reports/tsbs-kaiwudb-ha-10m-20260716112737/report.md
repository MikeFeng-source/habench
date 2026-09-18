# HABenchmark HA 实验报告：tsbs-kaiwudb-ha-10m

- **生成时间**：2026-07-16 12:46:41 +0800
- **UI**：[/#/experiment](/#/experiment)
- **实验 ID**：`tsbs-kaiwudb-ha-10m-20260716112737`
- **驱动**：—
- **阶段**：失败 (`FAILED`)
- **结论**：**失败**
- **说明**：tsbs_benchmark.cpu expected=199000 actual=163000 delta=-36000; total expected=199000 actual=163000 accountedInserts=163000 delta=-36000;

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
| 稳态 TPS | 247.6 |
| RTO | 1.28 min |
| 故障注入时刻 | 2026-07-16 11:33:05 +0800 |
| 业务恢复时刻 | 2026-07-16 11:34:22 +0800 |
| RPO（请求落差） | 163000 |
| RPO（数据行差绝对值） | 36000 |
| 一致性校验 | 失败 |
| Insert HA 对账 | 否 |
| Chaos | 关闭 |
| 窗口 TPS 时序 | avg=251.9 min=251.9 max=251.9 (n=130) |

## 6. Chaos

| 项 | 值 |
| --- | --- |
| 模式 | chaosblade |
| 场景 | kill-db-process |
| 目标主机 | — |
| UID | ce4751afa536889e |
| 已销毁 | 是 |
| 命令 | `[root@10.110.105.76] blade create process kill --process kwbase --signal 9` |
| 注入消息 | — |
| 周期间隔 (s) | 240 |

## 7. 实验时间线

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-07-16 11:27:37 +0800 | 已创建 | experiment created |
| 2026-07-16 11:27:37 +0800 | 准备中 | driver.prepare() |
| 2026-07-16 11:27:47 +0800 | 准备中 | insert HA baseline snapshot + accounting reset (write-burst before load) |
| 2026-07-16 11:27:47 +0800 | 预热 | starting load + governor |
| 2026-07-16 11:28:47 +0800 | 稳态基线 | timed load steady window |
| 2026-07-16 11:28:47 +0800 | 稳态基线 | insert HA write-burst: accounting window already open |
| 2026-07-16 11:33:05 +0800 | 故障注入 | cycle 1: insert HA continuous load during fault (no pre-fault quiesce) |
| 2026-07-16 11:33:05 +0800 | 故障注入 | cycle 1: wait 240s, injecting |
| 2026-07-16 11:33:08 +0800 | 故障注入 | cycle 1 fault injected scenario=kill-db-process chaosblade uid=ce4751afa536889e uid=ce4751afa536889e host=root@10.110.105.76 |
| 2026-07-16 11:33:08 +0800 | 恢复中 | cycle 1: measuring failover RTO (TPS recovery) |
| 2026-07-16 11:34:22 +0800 | 恢复中 | cycle 1 failover RTO=76854ms (TPS recovered to steady band) |
| 2026-07-16 11:34:22 +0800 | 恢复中 | cycle 1: recovering node after failover RTO |
| 2026-07-16 11:34:24 +0800 | 恢复中 | cycle 1 node recovered |
| 2026-07-16 11:38:24 +0800 | 恢复后稳态 | chaos cycles complete (1 round(s)) |
| 2026-07-16 11:38:35 +0800 | 恢复后稳态 | insert HA final snapshot captured |
| 2026-07-16 11:38:35 +0800 | 一致性验证 | consistency + RPO/RTO |
| 2026-07-16 11:38:35 +0800 | 失败 | tsbs_benchmark.cpu expected=199000 actual=163000 delta=-36000; total expected=199000 actual=163000 accountedInserts=163000 delta=-36000; |

## 8. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：``

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
