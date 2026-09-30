/*
 * Copyright 2026 habench Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.github.habench.bench.tsbs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.habench.bench.tsbs.load.InfluxdbLoader;
import com.github.habench.bench.tsbs.load.IotdbLoader;
import com.github.habench.bench.tsbs.load.InfluxSqlExecutor;
import com.github.habench.bench.tsbs.load.TsbsLoaders;
import com.github.habench.control.experiment.TsbsConfig;

import org.junit.jupiter.api.Test;

class TsbsIotdbInfluxdbTest {

  @Test
  void parseNewTargets() {
    assertEquals(TsbsTarget.IOTDB, TsbsTarget.parse("iotdb"));
    assertEquals(TsbsTarget.INFLUXDB, TsbsTarget.parse("influxdb"));
    assertEquals(TsbsTarget.INFLUXDB, TsbsTarget.parse("influx"));
  }

  @Test
  void loadersResolve() {
    TsbsConfig iotdb = new TsbsConfig();
    iotdb.setTarget("iotdb");
    assertTrue(TsbsLoaders.resolve(iotdb) instanceof com.github.habench.bench.tsbs.load.IotdbLoader);

    TsbsConfig influx = new TsbsConfig();
    influx.setTarget("influxdb");
    assertTrue(TsbsLoaders.resolve(influx) instanceof com.github.habench.bench.tsbs.load.InfluxdbLoader);
  }

  @Test
  void iotdbValueTupleStripsHostnameAndAppendsTags() {
    String tags = "('host_0','eu-west-1','dc','1','os','x86','SF','1','0','test')";
    String insert = "(1451606400000,1,2,3,4,5,6,7,8,9,10,'host_0')";
    String out = IotdbLoader.buildValueTuple(insert, tags);
    assertTrue(out.contains("'eu-west-1'"));
    assertTrue(out.startsWith("(1451606400000,"));
    assertTrue(!out.contains("'host_0')"));
  }

  @Test
  void influxTimestampLiteral() {
    String out = InfluxdbLoader.toInfluxValues("(1451606400000,1,2,'host_0')");
    assertEquals("(to_timestamp_millis(1451606400000),1,2,'host_0')", out);
  }

  @Test
  void influxLineProtocol() {
    String tags = "('host_0','eu-west-1','dc','1','os','x86','SF','1','0','test')";
    String insert = "(1451606400000,1,2,3,4,5,6,7,8,9,10,'host_0')";
    String lp = InfluxdbLoader.toLineProtocol(insert, tags, 10);
    assertTrue(lp.startsWith("cpu,hostname=host_0,region=eu-west-1"));
    assertTrue(lp.contains("usage_user1=1i"));
    assertTrue(lp.contains("usage_guest_nice1=10i"));
    assertTrue(lp.endsWith(" 1451606400000"));
  }

  @Test
  void influxBaseUrlNormalization() {
    assertEquals("http://127.0.0.1:8181",
        InfluxSqlExecutor.normalizeBaseUrl("jdbc:influxdb:http://127.0.0.1:8181"));
  }

  @Test
  void influxJsonBodyEscapesQuotes() {
    String body = InfluxSqlExecutor.jsonBody("benchmark", "SELECT 'a\"b'");
    assertEquals("{\"db\":\"benchmark\",\"q\":\"SELECT 'a\\\"b'\",\"format\":\"jsonl\"}", body);
  }

  @Test
  void scenariosMatchFeishuDoc() {
    assertEquals(100, TsbsScenarios.SCENARIO_1.scale());
    assertEquals(4_000, TsbsScenarios.SCENARIO_2.scale());
    assertEquals(100_000, TsbsScenarios.SCENARIO_3.scale());
    assertEquals(1_000_000, TsbsScenarios.SCENARIO_4.scale());
  }

  @Test
  void querySqlUsesTimeColumnForIotdb() {
    TsbsConfig cfg = new TsbsConfig();
    cfg.setTarget("iotdb");
    cfg.setColumns(10);
    cfg.setScale(100);
    cfg.setTimestampStart("2016-01-01T00:00:00Z");
    cfg.setTimestampEnd("2016-01-02T00:00:00Z");
    String sql = TsbsQuerySqlBuilder.build(cfg, "cpu", "count-all", 0);
    assertEquals("SELECT COUNT(*) FROM cpu", sql);
    sql = TsbsQuerySqlBuilder.build(cfg, "cpu", "high-cpu-1", 0);
    assertTrue(sql.contains("usage_user"));
    assertTrue(sql.contains("time >"));
  }

  @Test
  void influxQueryUsesTimestampMillisLiterals() {
    TsbsConfig cfg = new TsbsConfig();
    cfg.setTarget("influxdb");
    cfg.setColumns(10);
    cfg.setScale(10);
    cfg.setTimestampStart("2016-01-01T00:00:00Z");
    cfg.setTimestampEnd("2016-01-01T01:00:00Z");
    String sql = TsbsQuerySqlBuilder.build(cfg, "cpu", "single-groupby-1-1-1", 0);
    assertTrue(sql.contains("to_timestamp_millis("));
    assertTrue(sql.contains("usage_user1"));
    assertTrue(sql.contains("date_bin('1 minute'"));
  }

  @Test
  void iotdbGroupByRepeatsDateBin() {
    TsbsConfig cfg = new TsbsConfig();
    cfg.setTarget("iotdb");
    cfg.setColumns(10);
    cfg.setScale(10);
    cfg.setTimestampStart("2016-01-01T00:00:00Z");
    cfg.setTimestampEnd("2016-01-01T01:00:00Z");
    String sql = TsbsQuerySqlBuilder.build(cfg, "cpu", "single-groupby-1-1-1", 0);
    assertTrue(sql.contains("GROUP BY DATE_BIN(1m, time)"));
    assertTrue(!sql.contains("GROUP BY bucket"));
  }

  @Test
  void kaiwudbQueryUsesToTimestamp() {
    TsbsConfig cfg = new TsbsConfig();
    cfg.setTarget("kaiwudb2.0");
    cfg.setColumns(10);
    cfg.setScale(10);
    cfg.setTimestampStart("2016-01-01T00:00:00Z");
    cfg.setTimestampEnd("2016-01-01T01:00:00Z");
    String sql = TsbsQuerySqlBuilder.build(cfg, "benchmark.cpu", "single-groupby-1-1-1", 0);
    assertTrue(sql.contains("to_timestamp("));
    assertTrue(sql.contains("date_trunc('minute'"));
  }
}
