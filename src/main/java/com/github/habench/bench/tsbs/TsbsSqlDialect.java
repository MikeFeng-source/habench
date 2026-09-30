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

/** SQL dialect hints for TSBS cpu-only load/query across JDBC targets. */
public enum TsbsSqlDialect {
  /** PostgreSQL / KaiwuDB PG-wire ({@code k_timestamp}, multi-column metrics). */
  PG_LIKE("k_timestamp", "usage_user1", true, false),
  /** TDengine super-table ({@code ts}, single {@code usage_user} metric column). */
  TDENGINE("ts", "usage_user", false, true),
  /** IoTDB table model ({@code time}, multi-column metrics usage_user1..). */
  IOTDB("time", "usage_user1", true, false),
  /** InfluxDB 3 SQL ({@code time}, multi-column metrics usage_user1..). */
  INFLUXDB("time", "usage_user1", true, false);

  private final String timestampColumn;
  private final String primaryMetricColumn;
  private final boolean multiMetricColumns;
  private final boolean needsUseDatabase;

  TsbsSqlDialect(String timestampColumn, String primaryMetricColumn, boolean multiMetricColumns,
      boolean needsUseDatabase) {
    this.timestampColumn = timestampColumn;
    this.primaryMetricColumn = primaryMetricColumn;
    this.multiMetricColumns = multiMetricColumns;
    this.needsUseDatabase = needsUseDatabase;
  }

  public String timestampColumn() {
    return timestampColumn;
  }

  public String primaryMetricColumn() {
    return primaryMetricColumn;
  }

  public boolean multiMetricColumns() {
    return multiMetricColumns;
  }

  public boolean needsUseDatabase() {
    return needsUseDatabase;
  }

  public static TsbsSqlDialect forTarget(TsbsTarget target) {
    if (target == TsbsTarget.TDENGINE) {
      return TDENGINE;
    }
    if (target == TsbsTarget.IOTDB) {
      return IOTDB;
    }
    if (target == TsbsTarget.INFLUXDB) {
      return INFLUXDB;
    }
    return PG_LIKE;
  }
}
