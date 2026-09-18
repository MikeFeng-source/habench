# HABenchmark HA 实验报告：sysbench-oceanbase-ha-10m

- **生成时间**：2026-07-16 10:22:02 +0800
- **UI**：[/#/experiment](/#/experiment)
- **实验 ID**：`sysbench-oceanbase-ha-10m-20260716095928`
- **驱动**：—
- **阶段**：失败 (`FAILED`)
- **结论**：**失败**
- **说明**：sbtest2 expected=25983 actual=25985 delta=2; total expected=104136 actual=104138 accountedInserts=57332 delta=2;

> **看图请打开同目录 [`report.html`](report.html)**（浏览器打开）。 Cursor / VS Code 的 Markdown 预览默认禁用 `data:` 图片，外链也常不渲染。

## 1. 发压时序图

![TPS 时序](./tps.png)

文件：[`tps.png`](./tps.png) · 竖虚线为 inject / recover。

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | OceanBase CE |
| 数据库版本 | 5.7.25-OceanBase_CE-v4.5.0.0 |
| 连接策略 | round-robin |
| JDBC URL | `jdbc:mysql://10.110.105.75:2881/test?useSSL=false&allowPublicKeyRetrieval=true&useServerPrepStmts=true&rewriteBatchedStatements=true&useUnicode=true&characterEncoding=utf-8&connectTimeout=5000&socketTimeout=120000` |

## 3. 启动 / 重启命令

### 节点 `10.110.105.75`

**重启 / recoverCommand**：

```bash
bash -lc 'echo IyEvYmluL2Jhc2gKaWYgcGdyZXAgLXggb2JzZXJ2ZXIgPi9kZXYvbnVsbCAyPiYxOyB0aGVuCiAgZXhpdCAwCmZpCk9CX0hPTUU9L2RhdGEvZnl4L29jZWFuYmFzZQpCSU49IiRPQl9IT01FL29ic2VydmVyL2Jpbi9vYnNlcnZlciIKaWYgWyAhIC14ICIkQklOIiBdOyB0aGVuCiAgZWNobyByZWNvdmVyX2ZhaWxlZCBtaXNzaW5nX29ic2VydmVyX2JpbiBwYXRoPSRCSU4gPiYyCiAgZXhpdCAxCmZpCiMgL3RtcCBpcyBvZnRlbiBub2V4ZWM7IGtlZXAgc3RhcnRlciB1bmRlciBPQiBob21lLgpTVEFSVF9TSD0vZGF0YS9meXgvb2NlYW5iYXNlL2hhYmVuY2htYXJrLXN0YXJ0LW9ic2VydmVyLnNoCkxPRz0vZGF0YS9meXgvb2NlYW5iYXNlL29ic2VydmVyLWhhYmVuY2htYXJrLXJlY292ZXIubG9nCmNhdCA+ICIkU1RBUlRfU0giIDw8J0VPUycKIyEvYmluL2Jhc2gKY2QgL2RhdGEvZnl4L29jZWFuYmFzZSB8fCBleGl0IDEKZXhwb3J0IExEX0xJQlJBUllfUEFUSD0vZGF0YS9meXgvb2NlYW5iYXNlL29ic2VydmVyL2xpYiR7TERfTElCUkFSWV9QQVRIOis6JExEX0xJQlJBUllfUEFUSH0Kbm9odXAgLi9vYnNlcnZlci9iaW4vb2JzZXJ2ZXIgXAogIC1yICcxMC4xMTAuMTA1Ljc1OjI4ODI6Mjg4MTsxMC4xMTAuMTA1Ljc2OjI4ODI6Mjg4MTsxMC4xMTAuMTA1Ljc3OjI4ODI6Mjg4MScgXAogIC1wIDI4ODEgLVAgMjg4MiBcCiAgLXogem9uZTEgLW4gbXlfb2JfY2x1c3RlciAtYyAxNzg0MTAyMDYyIFwKICAtZCAvZGF0YS9meXgvb2NlYW5iYXNlL2RhdGEgXAogIC1vICdvYnNoZWxsX3BvcnQ9Mjg4NixfX21pbl9mdWxsX3Jlc291cmNlX3Bvb2xfbWVtb3J5PTIxNDc0ODM2NDgsc2NlbmFyaW89aHRhcCxjbHVzdGVyX25hbWU9bXlfb2JfY2x1c3RlcixhZG1pbl9wYXNzd29yZD15b3VyX3N0cm9uZ19wYXNzd29yZCxtZW1vcnlfbGltaXQ9OEcsZGF0YWZpbGVfc2l6ZT0yMEcsc3lzdGVtX21lbW9yeT0yRyxjcHVfY291bnQ9NCxsb2NhbF9pcD0xMC4xMTAuMTA1Ljc1LGxhcmdlX3F1ZXJ5X3RocmVzaG9sZD02MDBzLGVuYWJsZV9yZWNvcmRfdHJhY2VfbG9nPUZhbHNlLGVuYWJsZV9zeXNsb2dfcmVjeWNsZT0xLG1heF9zeXNsb2dfZmlsZV9jb3VudD0zMDAnIFwKICA+Pi9kYXRhL2Z5eC9vY2VhbmJhc2Uvb2JzZXJ2ZXItaGFiZW5jaG1hcmstcmVjb3Zlci5sb2cgMj4mMSAmCkVPUwpjaG93biBmZW5neW91eHU6ZmVuZ3lvdXh1ICIkU1RBUlRfU0giCmNobW9kICt4ICIkU1RBUlRfU0giCnJ1bnVzZXIgLXUgZmVuZ3lvdXh1IC0tICIkU1RBUlRfU0giCmk9MAp3aGlsZSBbICIkaSIgLWx0IDE4MCBdOyBkbwogIG9rPTEKICBwZ3JlcCAteCBvYnNlcnZlciA+L2Rldi9udWxsIDI+JjEgfHwgb2s9MAogIHNzIC1sbnQgMj4vZGV2L251bGwgfCBncmVwIC1xICI6Mjg4MSIgfHwgb2s9MAogIGlmIFsgIiRvayIgLWVxIDEgXTsgdGhlbgogICAgZXhpdCAwCiAgZmkKICBpPSQoKGkgKyAxKSkKICBzbGVlcCAxCmRvbmUKZWNobyByZWNvdmVyX2ZhaWxlZCBvYnNlcnZlciBob3N0PTEwLjExMC4xMDUuNzUgcG9ydD0yODgxIHNlZSAkTE9HID4mMgpwZ3JlcCAtYSBvYnNlcnZlciA+JjIgfHwgdHJ1ZQpleGl0IDEK | base64 -d | bash'
```

### 节点 `10.110.105.76`

**重启 / recoverCommand**：

```bash
bash -lc 'echo IyEvYmluL2Jhc2gKaWYgcGdyZXAgLXggb2JzZXJ2ZXIgPi9kZXYvbnVsbCAyPiYxOyB0aGVuCiAgZXhpdCAwCmZpCk9CX0hPTUU9L2RhdGEvZnl4L29jZWFuYmFzZQpCSU49IiRPQl9IT01FL29ic2VydmVyL2Jpbi9vYnNlcnZlciIKaWYgWyAhIC14ICIkQklOIiBdOyB0aGVuCiAgZWNobyByZWNvdmVyX2ZhaWxlZCBtaXNzaW5nX29ic2VydmVyX2JpbiBwYXRoPSRCSU4gPiYyCiAgZXhpdCAxCmZpCiMgL3RtcCBpcyBvZnRlbiBub2V4ZWM7IGtlZXAgc3RhcnRlciB1bmRlciBPQiBob21lLgpTVEFSVF9TSD0vZGF0YS9meXgvb2NlYW5iYXNlL2hhYmVuY2htYXJrLXN0YXJ0LW9ic2VydmVyLnNoCkxPRz0vZGF0YS9meXgvb2NlYW5iYXNlL29ic2VydmVyLWhhYmVuY2htYXJrLXJlY292ZXIubG9nCmNhdCA+ICIkU1RBUlRfU0giIDw8J0VPUycKIyEvYmluL2Jhc2gKY2QgL2RhdGEvZnl4L29jZWFuYmFzZSB8fCBleGl0IDEKZXhwb3J0IExEX0xJQlJBUllfUEFUSD0vZGF0YS9meXgvb2NlYW5iYXNlL29ic2VydmVyL2xpYiR7TERfTElCUkFSWV9QQVRIOis6JExEX0xJQlJBUllfUEFUSH0Kbm9odXAgLi9vYnNlcnZlci9iaW4vb2JzZXJ2ZXIgXAogIC1yICcxMC4xMTAuMTA1Ljc1OjI4ODI6Mjg4MTsxMC4xMTAuMTA1Ljc2OjI4ODI6Mjg4MTsxMC4xMTAuMTA1Ljc3OjI4ODI6Mjg4MScgXAogIC1wIDI4ODEgLVAgMjg4MiBcCiAgLXogem9uZTIgLW4gbXlfb2JfY2x1c3RlciAtYyAxNzg0MTAyMDYyIFwKICAtZCAvZGF0YS9meXgvb2NlYW5iYXNlL2RhdGEgXAogIC1vICdvYnNoZWxsX3BvcnQ9Mjg4NixfX21pbl9mdWxsX3Jlc291cmNlX3Bvb2xfbWVtb3J5PTIxNDc0ODM2NDgsc2NlbmFyaW89aHRhcCxjbHVzdGVyX25hbWU9bXlfb2JfY2x1c3RlcixhZG1pbl9wYXNzd29yZD15b3VyX3N0cm9uZ19wYXNzd29yZCxtZW1vcnlfbGltaXQ9OEcsZGF0YWZpbGVfc2l6ZT0yMEcsc3lzdGVtX21lbW9yeT0yRyxjcHVfY291bnQ9NCxsb2NhbF9pcD0xMC4xMTAuMTA1Ljc2LGxhcmdlX3F1ZXJ5X3RocmVzaG9sZD02MDBzLGVuYWJsZV9yZWNvcmRfdHJhY2VfbG9nPUZhbHNlLGVuYWJsZV9zeXNsb2dfcmVjeWNsZT0xLG1heF9zeXNsb2dfZmlsZV9jb3VudD0zMDAnIFwKICA+Pi9kYXRhL2Z5eC9vY2VhbmJhc2Uvb2JzZXJ2ZXItaGFiZW5jaG1hcmstcmVjb3Zlci5sb2cgMj4mMSAmCkVPUwpjaG93biBmZW5neW91eHU6ZmVuZ3lvdXh1ICIkU1RBUlRfU0giCmNobW9kICt4ICIkU1RBUlRfU0giCnJ1bnVzZXIgLXUgZmVuZ3lvdXh1IC0tICIkU1RBUlRfU0giCmk9MAp3aGlsZSBbICIkaSIgLWx0IDE4MCBdOyBkbwogIG9rPTEKICBwZ3JlcCAteCBvYnNlcnZlciA+L2Rldi9udWxsIDI+JjEgfHwgb2s9MAogIHNzIC1sbnQgMj4vZGV2L251bGwgfCBncmVwIC1xICI6Mjg4MSIgfHwgb2s9MAogIGlmIFsgIiRvayIgLWVxIDEgXTsgdGhlbgogICAgZXhpdCAwCiAgZmkKICBpPSQoKGkgKyAxKSkKICBzbGVlcCAxCmRvbmUKZWNobyByZWNvdmVyX2ZhaWxlZCBvYnNlcnZlciBob3N0PTEwLjExMC4xMDUuNzYgcG9ydD0yODgxIHNlZSAkTE9HID4mMgpwZ3JlcCAtYSBvYnNlcnZlciA+JjIgfHwgdHJ1ZQpleGl0IDEK | base64 -d | bash'
```

### 节点 `10.110.105.77`

**重启 / recoverCommand**：

```bash
bash -lc 'echo IyEvYmluL2Jhc2gKaWYgcGdyZXAgLXggb2JzZXJ2ZXIgPi9kZXYvbnVsbCAyPiYxOyB0aGVuCiAgZXhpdCAwCmZpCk9CX0hPTUU9L2RhdGEvZnl4L29jZWFuYmFzZQpCSU49IiRPQl9IT01FL29ic2VydmVyL2Jpbi9vYnNlcnZlciIKaWYgWyAhIC14ICIkQklOIiBdOyB0aGVuCiAgZWNobyByZWNvdmVyX2ZhaWxlZCBtaXNzaW5nX29ic2VydmVyX2JpbiBwYXRoPSRCSU4gPiYyCiAgZXhpdCAxCmZpCiMgL3RtcCBpcyBvZnRlbiBub2V4ZWM7IGtlZXAgc3RhcnRlciB1bmRlciBPQiBob21lLgpTVEFSVF9TSD0vZGF0YS9meXgvb2NlYW5iYXNlL2hhYmVuY2htYXJrLXN0YXJ0LW9ic2VydmVyLnNoCkxPRz0vZGF0YS9meXgvb2NlYW5iYXNlL29ic2VydmVyLWhhYmVuY2htYXJrLXJlY292ZXIubG9nCmNhdCA+ICIkU1RBUlRfU0giIDw8J0VPUycKIyEvYmluL2Jhc2gKY2QgL2RhdGEvZnl4L29jZWFuYmFzZSB8fCBleGl0IDEKZXhwb3J0IExEX0xJQlJBUllfUEFUSD0vZGF0YS9meXgvb2NlYW5iYXNlL29ic2VydmVyL2xpYiR7TERfTElCUkFSWV9QQVRIOis6JExEX0xJQlJBUllfUEFUSH0Kbm9odXAgLi9vYnNlcnZlci9iaW4vb2JzZXJ2ZXIgXAogIC1yICcxMC4xMTAuMTA1Ljc1OjI4ODI6Mjg4MTsxMC4xMTAuMTA1Ljc2OjI4ODI6Mjg4MTsxMC4xMTAuMTA1Ljc3OjI4ODI6Mjg4MScgXAogIC1wIDI4ODEgLVAgMjg4MiBcCiAgLXogem9uZTMgLW4gbXlfb2JfY2x1c3RlciAtYyAxNzg0MTAyMDYyIFwKICAtZCAvZGF0YS9meXgvb2NlYW5iYXNlL2RhdGEgXAogIC1vICdvYnNoZWxsX3BvcnQ9Mjg4NixfX21pbl9mdWxsX3Jlc291cmNlX3Bvb2xfbWVtb3J5PTIxNDc0ODM2NDgsc2NlbmFyaW89aHRhcCxjbHVzdGVyX25hbWU9bXlfb2JfY2x1c3RlcixhZG1pbl9wYXNzd29yZD15b3VyX3N0cm9uZ19wYXNzd29yZCxtZW1vcnlfbGltaXQ9OEcsZGF0YWZpbGVfc2l6ZT0yMEcsc3lzdGVtX21lbW9yeT0yRyxjcHVfY291bnQ9NCxsb2NhbF9pcD0xMC4xMTAuMTA1Ljc3LGxhcmdlX3F1ZXJ5X3RocmVzaG9sZD02MDBzLGVuYWJsZV9yZWNvcmRfdHJhY2VfbG9nPUZhbHNlLGVuYWJsZV9zeXNsb2dfcmVjeWNsZT0xLG1heF9zeXNsb2dfZmlsZV9jb3VudD0zMDAnIFwKICA+Pi9kYXRhL2Z5eC9vY2VhbmJhc2Uvb2JzZXJ2ZXItaGFiZW5jaG1hcmstcmVjb3Zlci5sb2cgMj4mMSAmCkVPUwpjaG93biBmZW5neW91eHU6ZmVuZ3lvdXh1ICIkU1RBUlRfU0giCmNobW9kICt4ICIkU1RBUlRfU0giCnJ1bnVzZXIgLXUgZmVuZ3lvdXh1IC0tICIkU1RBUlRfU0giCmk9MAp3aGlsZSBbICIkaSIgLWx0IDE4MCBdOyBkbwogIG9rPTEKICBwZ3JlcCAteCBvYnNlcnZlciA+L2Rldi9udWxsIDI+JjEgfHwgb2s9MAogIHNzIC1sbnQgMj4vZGV2L251bGwgfCBncmVwIC1xICI6Mjg4MSIgfHwgb2s9MAogIGlmIFsgIiRvayIgLWVxIDEgXTsgdGhlbgogICAgZXhpdCAwCiAgZmkKICBpPSQoKGkgKyAxKSkKICBzbGVlcCAxCmRvbmUKZWNobyByZWNvdmVyX2ZhaWxlZCBvYnNlcnZlciBob3N0PTEwLjExMC4xMDUuNzcgcG9ydD0yODgxIHNlZSAkTE9HID4mMgpwZ3JlcCAtYSBvYnNlcnZlciA+JjIgfHwgdHJ1ZQpleGl0IDEK | base64 -d | bash'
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
| 稳态 TPS | 114.2 |
| RTO | 6.47 min |
| 故障注入时刻 | 2026-07-16 10:02:59 +0800 |
| 业务恢复时刻 | 2026-07-16 10:09:27 +0800 |
| RPO（请求落差） | 57332 |
| RPO（数据行差绝对值） | 2 |
| 一致性校验 | 失败 |
| Insert HA 对账 | 否 |
| Chaos | 关闭 |
| 窗口 TPS 时序 | avg=89.5 min=47.9 max=121.1 (n=70) |

## 6. Chaos

| 项 | 值 |
| --- | --- |
| 模式 | chaosblade |
| 场景 | kill-db-process |
| 目标主机 | — |
| UID | ssh-inject-19f68a9b81e |
| 已销毁 | 是 |
| 命令 | `[root@10.110.105.76] ssh-inject: bash -lc 'echo IyEvYmluL2Jhc2gKcGtpbGwgLTkgb2JzZXJ2ZXIgfHwgdHJ1ZQppPTAKd2hpbGUgWyAiJGkiIC1sdCA2MCBdOyBkbwogIGFsaXZlPTAKICBwZ3JlcCAteCBvYnNlcnZlciA+L2Rldi9udWxsIDI+JjEgJiYgYWxpdmU9MQogIHNzIC1sbnQgMj4vZGV2L251bGwgfCBncmVwIC1xICI6Mjg4MSIgJiYgYWxpdmU9MQogIGlmIFsgIiRhbGl2ZSIgLWVxIDAgXTsgdGhlbgogICAgZXhpdCAwCiAgZmkKICBpPSQoKGkgKyAxKSkKICBzbGVlcCAxCmRvbmUKZWNobyBpbmplY3RfZmFpbGVkIG9ic2VydmVyIHN0aWxsX3J1bm5pbmcgaG9zdD0xMC4xMTAuMTA1Ljc2ID4mMgpwZ3JlcCAtYSBvYnNlcnZlciA+JjIgfHwgdHJ1ZQpleGl0IDEK | base64 -d | bash'` |
| 注入消息 | — |
| 周期间隔 (s) | 120 |

## 7. 实验时间线

| 时间 (UTC+8) | 阶段 | 消息 |
| --- | --- | --- |
| 2026-07-16 09:59:28 +0800 | 已创建 | experiment created |
| 2026-07-16 09:59:28 +0800 | 准备中 | driver.prepare() |
| 2026-07-16 09:59:40 +0800 | 预热 | starting load + governor |
| 2026-07-16 10:00:40 +0800 | 稳态基线 | timed load steady window |
| 2026-07-16 10:00:41 +0800 | 稳态基线 | insert HA baseline snapshot + accounting reset |
| 2026-07-16 10:02:59 +0800 | 故障注入 | cycle 1: insert HA continuous load during fault (no pre-fault quiesce) |
| 2026-07-16 10:02:59 +0800 | 故障注入 | cycle 1: wait 120s, injecting |
| 2026-07-16 10:03:01 +0800 | 故障注入 | cycle 1 fault injected scenario=kill-db-process chaosblade uid=ssh-inject-19f68a9b81e uid=ssh-inject-19f68a9b81e host=root@10.110.105.76 |
| 2026-07-16 10:03:01 +0800 | 故障注入 | cycle 1: blacklisted 1 JDBC endpoint(s) + soft-reconnect workers after inject |
| 2026-07-16 10:03:01 +0800 | 恢复中 | cycle 1: measuring failover RTO (TPS recovery) |
| 2026-07-16 10:09:27 +0800 | 恢复中 | cycle 1 failover RTO=387956ms (TPS recovered to steady band) |
| 2026-07-16 10:09:27 +0800 | 恢复中 | cycle 1: recovering node after failover RTO |
| 2026-07-16 10:09:29 +0800 | 恢复中 | cycle 1 node recovered |
| 2026-07-16 10:11:29 +0800 | 恢复后稳态 | chaos cycles complete (1 round(s)) |
| 2026-07-16 10:11:29 +0800 | 恢复后稳态 | insert HA final snapshot captured |
| 2026-07-16 10:11:29 +0800 | 一致性验证 | consistency + RPO/RTO |
| 2026-07-16 10:11:29 +0800 | 失败 | sbtest2 expected=25983 actual=25985 delta=2; total expected=104136 actual=104138 accountedInserts=57332 delta=2; |

## 8. 附录

- 输入 URL：`http://127.0.0.1:8080/#/experiment`
- API 基址：``

---

*由 habenchmark-ha-report / generate_ha_report.py 自动生成。*
