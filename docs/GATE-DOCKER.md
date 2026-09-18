# habench 实验室门禁 Docker

面向 **可用性 / 起门禁 / 多库 JDBC 联通冒烟**，**不是** dbench 性能报告基线。

| 角色 | 是什么 | 容器 |
|------|--------|------|
| **Runner** | 跑 `ci-gate.sh` / Maven / 短实验 | `kaiwu_dev`（原 id `8dee81fb2586`） |
| **Targets** | 旁挂 JDBC 目标库 | `habench-gate-*`（compose） |

```text
kaiwu_dev (JDK11 + Maven + 本仓库 + docker.sock)
        │  JDBC
        ├── habench-gate-postgres :15432
        ├── habench-gate-mysql    :13306
        ├── habench-gate-tdengine :16041
        ├── [optional] tidb           :14000
        └── [optional] oceanbase      :12881
KaiwuDB：用实验室已有集群（GATE_KAIWUDB_JDBC），不塞进本 compose
```

## 为什么不把全家桶装进同一个容器

- 门禁要的是「能连、能跑完 noop」，不是同机假集群冒充 HA
- TiDB / OceanBase / KaiwuDB 真集群装进 runner 会拖垮门禁稳定性
- Runner 挂 `docker.sock` 后可用 Testcontainers（L1）和 compose 管 targets

## 一次性准备

在**宿主机**执行（需能访问 `/var/run/docker.sock`）：

```bash
cd /home/blackhole/project/go/src/github.com/benchmark

chmod +x scripts/gate/*.sh

# 1) 重建 runner：保留 gitee.com 挂载，增加 github.com + docker.sock
./scripts/gate/recreate-runner.sh
# 旧容器会改名为 kaiwu_dev.pre-gate.<timestamp>，确认后再 docker rm

# 2) 容器内装 JDK11 / Maven / docker CLI
./scripts/gate/bootstrap-runner.sh

# 3) 拉起默认目标库（PG + MySQL + TDengine）
./scripts/gate/up-targets.sh
./scripts/gate/wait-targets.sh
./scripts/gate/check-targets.sh

# 可选：
# ./scripts/gate/up-targets.sh --with-tidb
# ./scripts/gate/up-targets.sh --with-oceanbase   # 首次启动很慢
# ./scripts/gate/up-targets.sh --all
```

复制环境文件（可按需改）：

```bash
cp src/main/resources/deploy/docker/gate/gate.env.example \
   src/main/resources/deploy/docker/gate/gate.env
```

## 日常跑门禁

```bash
# A. 默认 CI 门禁（不连真实库）— 与 GitHub Actions 一致
./scripts/gate/run-lab-gate.sh

# B. 在 runner 容器内跑同一套
./scripts/gate/run-lab-gate.sh --inside-runner

# C. 先确认 targets TCP，再跑门禁；并开 L1 smoke
./scripts/gate/run-lab-gate.sh --with-targets --with-l1-smoke
```

等价直接调用：

```bash
./scripts/ci-gate.sh
./scripts/ci-gate.sh --with-l1-smoke
./scripts/smoke-experiment.sh --l0-only
```

## 门禁分层对照

| 层 | 命令 | 是否需要 Targets |
|----|------|------------------|
| L0 / CI | `./scripts/ci-gate.sh` | 否 |
| L1 | `--with-l1-smoke`（Testcontainers PG 或 `SMOKE_JDBC_URL`） | Docker sock 或 URL |
| L2 联通 | `check-targets.sh` + 短 noop YAML | 是（本 compose） |
| L3 真 HA Kill | 实验室三节点 | **禁止**用本 compose 冒充 |

## 端口与账号（默认）

| 服务 | Host 端口 | 用户 / 密码 / 库 |
|------|-----------|------------------|
| PostgreSQL | 15432 | postgres / postgres / postgres |
| MySQL 8 | 13306 | bench / bench / bench（root/root） |
| TDengine | 16041 (REST/JDBC) | 镜像默认 |
| TiDB（profile） | 14000 | root / （空） |
| OceanBase（profile） | 12881 | 见镜像文档（root@sys） |

从 **kaiwu_dev 内**连 host 发布端口：用 `GATE_HOST=172.17.0.1`（见 `gate.env.example`）。

## KaiwuDB / 真集群

本门禁 compose **不内置** KaiwuDB 三节点。若要验 KaiwuDB 驱动：

```bash
export GATE_KAIWUDB_JDBC='jdbc:postgresql://10.110.105.75:26267/...'
# 自行跑 generated smoke / 短 sysbench noop
```

## 清理

```bash
./scripts/gate/down-targets.sh
# runner 本身不删；旧备份：docker rm kaiwu_dev.pre-gate.*
```

## 相关入口

- CI：`scripts/ci-gate.sh`、`.github/workflows/ci-gate.yml`
- 测试计划：`docs/habench-test-plan.md` §0.3
- Compose：`src/main/resources/deploy/docker/gate/docker-compose.gate.yml`
