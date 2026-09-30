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

/** Supported TSBS database targets (Java-native load path). */
public enum TsbsTarget {
  KAIWUDB2_0("kaiwudb2.0"),
  KAIWUDB1_2("kaiwudb1.2"),
  KAIWUDB1_1("kaiwudb1.1"),
  KAIWUDB1_0("kaiwudb1.0"),
  TDENGINE("TDengine"),
  /** Apache IoTDB table-model SQL inserts. */
  IOTDB("iotdb"),
  /** InfluxDB 3.x (line-protocol write + HTTP SQL query). */
  INFLUXDB("influxdb"),
  /** Plain PostgreSQL schema/table inserts (smoke / PG-wire peers). */
  POSTGRESQL("postgresql");

  private final String id;

  TsbsTarget(String id) {
    this.id = id;
  }

  public String id() {
    return id;
  }

  public boolean isKaiwudb() {
    return this == KAIWUDB2_0 || this == KAIWUDB1_2 || this == KAIWUDB1_1 || this == KAIWUDB1_0;
  }

  public static TsbsTarget parse(String raw) {
    if (raw == null || raw.trim().isEmpty()) {
      return POSTGRESQL;
    }
    String value = raw.trim();
    for (TsbsTarget target : values()) {
      if (target.id.equalsIgnoreCase(value)) {
        return target;
      }
    }
    if ("postgres".equalsIgnoreCase(value) || "pg".equalsIgnoreCase(value)) {
      return POSTGRESQL;
    }
    if ("kwdb".equalsIgnoreCase(value)) {
      return KAIWUDB2_0;
    }
    if ("influx".equalsIgnoreCase(value)) {
      return INFLUXDB;
    }
    throw new IllegalArgumentException(
        "unsupported TSBS target: " + raw
            + " (supported: postgresql, TDengine, iotdb, influxdb, kaiwudb2.0, ...)");
  }
}
