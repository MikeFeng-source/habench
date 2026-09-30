# Lab (10.110.105.75/76/77) TSBS smoke profiles

冒烟：`scale=10` · 模拟窗 1h · `steadySec=30` · 无 HA。

| 库 | Write | Read | 连接 |
|----|-------|------|------|
| IoTDB 2.0.10 | `tsbs-iotdb-lab-write-smoke.yaml` | `tsbs-iotdb-lab-read-smoke.yaml` | `jdbc:iotdb://75\|76\|77:6667/?sql_dialect=table` |
| TDengine 3.x | `tsbs-tdengine-lab-write-smoke.yaml` | `tsbs-tdengine-lab-read-smoke.yaml` | `jdbc:TAOS-RS://75\|76\|77:6042/` + `RestfulDriver` |
| KaiwuDB | `tsbs-kaiwudb-lab-write-smoke.yaml` | `tsbs-kaiwudb-lab-read-smoke.yaml` | PG `75:26267` / `76:26268` / `77:26269` |
| InfluxDB 3.11 | `tsbs-influxdb-lab-write-smoke.yaml` | `tsbs-influxdb-lab-read-smoke.yaml` | `http://10.110.105.75:8181`（LP 写 + SQL 查） |

```bash
cd target/run
cp -f ../../src/main/resources/props.iotdb.lab.example props.iotdb.lab
cp -f ../../src/main/resources/props.tdengine.lab.example props.tdengine.lab
cp -f ../../src/main/resources/props.kaiwudb.lab.example props.kaiwudb.lab
cp -f ../../src/main/resources/props.influxdb.lab.example props.influxdb.lab

./runExperiment.sh ../../generated/lab/tsbs-iotdb-lab-write-smoke.yaml
./runExperiment.sh ../../generated/lab/tsbs-iotdb-lab-read-smoke.yaml
./runExperiment.sh ../../generated/lab/tsbs-tdengine-lab-write-smoke.yaml
./runExperiment.sh ../../generated/lab/tsbs-tdengine-lab-read-smoke.yaml
./runExperiment.sh ../../generated/lab/tsbs-kaiwudb-lab-write-smoke.yaml
./runExperiment.sh ../../generated/lab/tsbs-kaiwudb-lab-read-smoke.yaml
./runExperiment.sh ../../generated/lab/tsbs-influxdb-lab-write-smoke.yaml
./runExperiment.sh ../../generated/lab/tsbs-influxdb-lab-read-smoke.yaml
```

**TDengine 说明**：集群 endpoint 为 `server75/76/worker77:6030`，本机无 FQDN 时 native JNI 连不上；
taosadapter `:6042` 上用 Restful（`TAOS-RS`）可从压测机直连。`:6041` 未监听。

**InfluxDB 说明**（75）：
- 二进制 `/data/fyx/influxdb/influxdb3`（需旁路 `python/`，`$ORIGIN/python/lib`）
- 数据目录 `/data/fyx/ssd/influxdb-data`
- 启动：`/data/fyx/influxdb/start.sh` → `0.0.0.0:8181`
- token 见 75 上 `/data/fyx/ssd/influxdb-data/admin-token.txt`

## 验证结果（2026-09-28，本机 → 75/76/77）

| 库 | Write | Read |
|----|-------|------|
| IoTDB | **3600 rows** | **ok=20 fail=0** |
| TDengine | **3600 rows** | **ok=20 fail=0** |
| KaiwuDB | **3600 rows** | **ok=20 fail=0** |
| InfluxDB | **3600 rows** · COUNT=3600 | **ok=20 fail=0** |

配套修复：IoTDB `GROUP BY DATE_BIN(...)`（2.0.10 不认 alias）；KaiwuDB `to_timestamp`/`date_trunc`；TDengine `ALTER DATABASE … KEEP 36500`。
