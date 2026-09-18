# TiDB 高可用注入实验报告

> HABenchmark · `sysbench-tidb-ha-20260715082931` · 2026-07-15

**状态：PASSED ✅** — RTO/RPO/校验均达标

## 一句话结论

向随机数据节点注入进程 Kill 后，约 6.15 分钟恢复可服务能力；RPO 为 0，最终行数校验通过。实验结论 PASS。

## 关键指标

| 指标 | 结果 |
|------|------|
| 数据库 | TiDB v7.5.1 |
| 场景 | sysbench oltp_read_write · 8 线程 · 60 表 × 10000 行 |
| 时长 | 20 分钟 |
| 故障注入 | 进程 Kill（随机数据节点） |
| RTO | **6.15 分钟** |
| RPO | **0 s** |
| 峰值 TPS | 1875.64 |
| 恢复后稳态 TPS | 1722.49 |
| P95 延迟 | 18.53 ms |
| 数据校验 | **通过** |

## TPS 曲线

![TPS](tps.png)

---

- **生成时间**：2026-07-15 08:44:27 +0800
- **UI**：[/#/experiment](/#/experiment)
- **实验 ID**：`sysbench-tidb-ha-20260715082931`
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
| 数据库名称 | TiDB |
| 数据库版本 | 8.0.11-TiDB-v8.5.0 |
| 连接策略 | round-robin |
| JDBC URL | `jdbc:mysql://10.110.105.75:4000/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&tcpKeepAlive=true&connectTimeout=5000&socketTimeout=30000` |

## 3. 启动 / 重启命令

### 节点 `10.110.105.75`

**启动（从 recover 解析）**：

```bash
systemctl start tikv-20160 tidb-4000 || true
```

**重启 / recoverCommand**：

```bash
bash -lc 'set -e; systemctl start tikv-20160 tidb-4000 || true; for i in $(seq 1 120); do ok=1; ss -lnt 2>/dev/null | grep -qE ":20160( |$)" || ok=0; ss -lnt 2>/dev/null | grep -qE ":4000( |$)" || ok=0; pgrep -x tikv-server >/dev/null 2>&1 || ok=0; pgrep -x tidb-server >/dev/null 2>&1 || ok=0; [ "$ok" -eq 1 ] && exit 0; sleep 1; done; echo recover_failed units=tidb-4000,tikv-20160 >&2; systemctl status tidb-4000 tikv-20160 --no-pager >&2 || true; exit 1'
```

### 节点 `10.110.105.76`

**启动（从 recover 解析）**：

```bash
systemctl start tikv-20160 tidb-4000 || true
```

**重启 / recoverCommand**：

```bash
bash -lc 'set -e; systemctl start tikv-20160 tidb-4000 || true; for i in $(seq 1 120); do ok=1; ss -lnt 2>/dev/null | grep -qE ":20160( |$)" || ok=0; ss -lnt 2>/dev/null | grep -qE ":4000( |$)" || ok=0; pgrep -x tikv-server >/dev/null 2>&1 || ok=0; pgrep -x tidb-server >/dev/null 2>&1 || ok=0; [ "$ok" -eq 1 ] && exit 0; sleep 1; done; echo recover_failed units=tidb-4000,tikv-20160 >&2; systemctl status tidb-4000 tikv-20160 --no-pager >&2 || true; exit 1'
```

### 节点 `10.110.105.77`

**启动（从 recover 解析）**：

```bash
systemctl start tikv-20160 tidb-4000 || true
```

**重启 / recoverCommand**：

```bash
bash -lc 'set -e; systemctl start tikv-20160 tidb-4000 || true; for i in $(seq 1 120); do ok=1; ss -lnt 2>/dev/null | grep -qE ":20160( |$)" || ok=0; ss -lnt 2>/dev/null | grep -qE ":4000( |$)" || ok=0; pgrep -x tikv-server >/dev/null 2>&1 || ok=0; pgrep -x tidb-server >/dev/null 2>&1 || ok=0; [ "$ok" -eq 1 ] && exit 0; sleep 1; done; echo recover_failed units=tidb-4000,tikv-20160 >&2; systemctl status tidb-4000 tikv-20160 --no-pager >&2 || true; exit 1'
```

## 4. 数据库节点硬件配置

| 主机 | CPU | 内存 | 磁盘 | 内核 |
| --- | --- | --- | --- | --- |
| 10.110.105.75 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 28Gi used | sda 447.1G rota=0 SAMSUNG; sdb 447.1G rota=0 SAMSUNG; sdc 894.3G rota=0 Micron_5300_MTFD; sdd 7.3T rota=1 HGST; sde 3.6T rota=1 TOSHIBA; sdf 7.3T rota=1 HGST; sdg 7.3T rota=1 HGST; sdh 7.3T rota=1 HGST; | Linux 6.8.0-86-generic x86_64 |
| 10.110.105.76 | 96C Intel(R) Xeon(R) Gold 5318Y CPU @ 2.10GHz | 755Gi total / 12Gi used | sda 894.3G rota=0 INTEL; sdb 894.3G rota=0 Micron_5300_MTFD; sdc 3.6T rota=1 ST4000NM000A-2HZ; sdd 447.1G rota=0 LOGICAL; | Linux 6.8.0-107-generic x86_64 |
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
MEM=755Gi total / 12Gi used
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
| 稳态 TPS | 188.4 |
| RTO | 6.15 min |
| 故障注入时刻 | 2026-07-15 08:32:59 +0800 |
| 业务恢复时刻 | 2026-07-15 08:39:08 +0800 |
| RPO（请求落差） | 120778 |
| RPO（数据行差绝对值） | 0 |
| 一致性校验 | 通过 |
| Insert HA 对账 | 否 |
| Chaos | 关闭 |
| 窗口 TPS 时序 | avg=195.5 min=51.0 max=205.2 (n=68) |

## 6. Chaos

| 项 | 值 |
| --- | --- |
| 模式 | chaosblade |
| 场景 | kill-db-process |
| 目标主机 | — |
| UID | ssh-inject-19f6334ada0 |
| 已销毁 | 是 |
| 命令 | `[root@10.110.105.75] ssh-inject: bash -lc 'set -e; systemctl stop tidb-4000 tikv-20160; for i in $(seq 1 45); do alive=0; pgrep -x tidb-server >/dev/null 2>&1 && alive=1; pgrep -x tikv-server >/dev/null 2>&1 && alive=1; ss -lnt 2>/dev/null | grep -q ":4000 " && alive=1; ss -lnt 2>/dev/null | grep -q ":4000$" && alive=1; ss -lnt 2>/dev/null | grep -q ":20160 " && alive=1; ss -lnt 2>/dev/null | grep -q ":20160$" && alive=1; if [ "$alive" -eq 0 ]; then exit 0; fi; sleep 1; done; echo inject_failed units=tidb-4000,tikv-20160 still_running >&2; systemctl status tidb-4000 tikv-20160 --no-pager >&2 || true; pgrep -a tidb-server >&2 || true; pgrep -a tikv-server >&2 || true; exit 1'` |
| 注入消息 | — |
| 周期间隔 (s) | 120 |

## 7. 实验时间线

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-07-15 08:29:31 +0800 | 已创建 | experiment created |
| 2026-07-15 08:29:31 +0800 | 准备中 | driver.prepare() |
| 2026-07-15 08:29:41 +0800 | 预热 | starting load + governor |
| 2026-07-15 08:30:41 +0800 | 稳态基线 | timed load steady window |
| 2026-07-15 08:30:41 +0800 | 稳态基线 | insert HA baseline snapshot + accounting reset |
| 2026-07-15 08:32:59 +0800 | 故障注入 | cycle 1: insert HA continuous load during fault (no pre-fault quiesce) |
| 2026-07-15 08:32:59 +0800 | 故障注入 | cycle 1: wait 120s, injecting |
| 2026-07-15 08:33:00 +0800 | 故障注入 | cycle 1 fault injected scenario=kill-db-process chaosblade uid=ssh-inject-19f6330f4ff uid=ssh-inject-19f6330f4ff host=root@10.110.105.77 |
| 2026-07-15 08:33:00 +0800 | 故障注入 | cycle 1: blacklisted 1 JDBC endpoint(s) + soft-reconnect workers after inject |
| 2026-07-15 08:35:00 +0800 | 恢复中 | cycle 1: wait 120s, recovering |
| 2026-07-15 08:35:03 +0800 | 恢复中 | cycle 1 recovered |
| 2026-07-15 08:37:03 +0800 | 故障注入 | cycle 2: insert HA continuous load during fault (no pre-fault quiesce) |
| 2026-07-15 08:37:03 +0800 | 故障注入 | cycle 2: wait 120s, injecting |
| 2026-07-15 08:37:04 +0800 | 故障注入 | cycle 2 fault injected scenario=kill-db-process chaosblade uid=ssh-inject-19f6334ada0 uid=ssh-inject-19f6334ada0 host=root@10.110.105.75 |
| 2026-07-15 08:37:04 +0800 | 故障注入 | cycle 2: blacklisted 1 JDBC endpoint(s) + soft-reconnect workers after inject |
| 2026-07-15 08:39:04 +0800 | 恢复中 | cycle 2: wait 120s, recovering |
| 2026-07-15 08:39:08 +0800 | 恢复中 | cycle 2 recovered |
| 2026-07-15 08:41:08 +0800 | 恢复后稳态 | chaos cycles complete (2 round(s)) |
| 2026-07-15 08:41:09 +0800 | 恢复后稳态 | insert HA final snapshot captured |
| 2026-07-15 08:41:09 +0800 | 一致性验证 | consistency + RPO/RTO |
| 2026-07-15 08:41:09 +0800 | 已完成 | experiment completed |

## 8. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：``

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
