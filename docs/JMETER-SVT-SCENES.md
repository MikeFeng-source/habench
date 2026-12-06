# JMeter SVT 行业场景（kwjdbc-svt）

habench 将五个行业时序场景作为一等公民 `driver.type`：

`shig` · `baoguang` · `digital_ent` · `pipec` · `sgcc`

资产位于 [`third_party/kwjdbc-svt`](../third_party/kwjdbc-svt)。运行时拉起本机 Apache JMeter，经 `JMeterLoadDriver` 接入编排与 HA。

## 前置

1. **JMeter 5.6.3**：设置 `JMETER_HOME`，或配置 `experiment.driver.jmeter.home`（默认会探测 `/home/blackhole/tools/apache-jmeter-5.6.3`）。
2. **扩展 jar**：`third_party/kwjdbc-svt/lib/` 下需有
   - `kaiwudb-svt-sampler-1.2.0-SNAPSHOT.jar`
   - `kaiwudb-jdbc-2.1.0.jar`  
   缺失时执行：`third_party/kwjdbc-svt/scripts/sync-jars.sh [path-to-kwjdbc-svt/docker/mvn/jars]`
3. **目标库**：JMeter `plan.jmx` 仅 **KaiwuDB**。TDengine、InfluxDB、IoTDB（以及 KaiwuDB）的重工写入走 TSBS `useCase: shig`，三张表 `cnc` / `electmeter` / `tighten`。生成配置：`python3 scripts/lab/generate_tsbs_scenarios.py --use-case shig`。`connections[0].url` 会映射为 `-Juser.db.url`（及 baoguang 的 `db_user` / `db_name`）。
4. **sgcc**：必须配置 `driver.jmeter.sampleDataFile` 指向写入用 `data.csv`；HTTP 读侧 webapp 可选（`-Juser.read.webapp_*`）。

## 性能示例

```bash
cd target/run
./runExperiment.sh profiles/experiment-jmeter-shig-local.example.yaml
```

同类：`experiment-jmeter-{baoguang,digital_ent,pipec,sgcc}-local.example.yaml`。

## HA

默认 **故障中持续发压**（`phases.quiesceBeforeFault: false`），RTO 由 Console TPS（JTL 采样）回升判定。

若需注入前暂停：设 `quiesceBeforeFault: true`，驱动对 JMeter 进程发 `SIGSTOP` / `SIGCONT`。

示例：

- `profiles/vendor/experiment-jmeter-shig-chaosblade-ha.example.yaml`
- `profiles/vendor/experiment-jmeter-baoguang-chaosblade-ha.example.yaml`

其它场景把 `driver.type` 改成对应 scene 即可。

## 多节点 JDBC

连接池在 JMeter 进程内；多主机依赖 KaiwuDB JDBC URL 写法，通过 `connections` 或 `driver.jmeter.props` 的 `-J` 覆盖传入（不做 habench 侧 `JdbcFailoverAware`）。

## 结果目录

默认 JTL / 日志：`target/run/jmeter-results/<scene>/`。
