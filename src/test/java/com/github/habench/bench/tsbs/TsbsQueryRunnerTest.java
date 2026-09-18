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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.github.habench.control.experiment.TsbsConfig;

class TsbsQueryRunnerTest {

  @Test
  void buildSqlUsesSingleGroupbyWindowAndHost() {
    TsbsConfig cfg = base("kaiwudb2.0");
    String sql = TsbsQueryRunner.buildSql(cfg, "benchmark.cpu", "single-groupby-1-1-1", 0);
    assertTrue(sql.contains("benchmark.cpu"));
    assertTrue(sql.contains("host_0"));
    assertTrue(sql.contains("GROUP BY bucket") || sql.contains("MAX(usage_user1)"));
    assertTrue(sql.contains("k_timestamp"));
  }

  @Test
  void buildSqlUsesTsColumnForTdengineLastpoint() {
    TsbsConfig cfg = base("TDengine");
    String sql = TsbsQueryRunner.buildSql(cfg, "cpu", "lastpoint", 0);
    assertTrue(sql.contains("ORDER BY ts"));
  }

  @Test
  void buildSqlDoubleGroupbyUsesHostname() {
    TsbsConfig cfg = base("postgresql");
    String sql = TsbsQueryRunner.buildSql(cfg, "benchmark.cpu", "double-groupby-1", 0);
    assertTrue(sql.contains("GROUP BY hostname"));
    assertTrue(sql.contains("hour_bucket") || sql.contains("AVG("));
  }

  @Test
  void buildSqlHighCpuFiltersUsage() {
    TsbsConfig cfg = base("postgresql");
    String sql = TsbsQueryRunner.buildSql(cfg, "benchmark.cpu", "high-cpu-1", 0);
    assertTrue(sql.contains("usage_user1 > 90"));
    assertTrue(sql.contains("host_0"));
  }

  @Test
  void buildSqlCpuMaxAllGroupsByHour() {
    TsbsConfig cfg = base("postgresql");
    String sql = TsbsQueryRunner.buildSql(cfg, "benchmark.cpu", "cpu-max-all-1", 0);
    assertTrue(sql.contains("MAX(usage_user1)"));
    assertFalse(sql.contains("/* queryType="));
  }

  @Test
  void buildSqlGroupbyOrderbyLimit() {
    TsbsConfig cfg = base("postgresql");
    String sql = TsbsQueryRunner.buildSql(cfg, "benchmark.cpu", "groupby-orderby-limit", 0);
    assertTrue(sql.contains("ORDER BY max_usage DESC"));
    assertTrue(sql.contains("LIMIT 5"));
  }

  private static TsbsConfig base(String target) {
    TsbsConfig cfg = new TsbsConfig();
    cfg.setTarget(target);
    cfg.setDbName("benchmark");
    cfg.setScale(10);
    cfg.setColumns(10);
    cfg.setTimestampStart("2016-01-01T00:00:00Z");
    cfg.setTimestampEnd("2016-01-02T00:00:00Z");
    return cfg;
  }
}
