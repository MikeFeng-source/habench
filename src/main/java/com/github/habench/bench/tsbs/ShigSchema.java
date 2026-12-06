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

import java.util.Random;

/**
 * Heavy-industry (山东重工 / shig) measurements shared by KaiwuDB, TDengine,
 * InfluxDB, and IoTDB. Three series, ten numeric fields each, matching the
 * kwjdbc-svt tables {@code t_cnc}, {@code t_electmeter}, and {@code t_tighten}.
 * Decimals from the seed SQL are scaled to integers (volts ×10, torque ×10).
 */
public final class ShigSchema {
  public static final String USE_CASE = "shig";
  public static final String[] TABLES = {"cnc", "electmeter", "tighten"};

  private static final String[] CNC = {
      "sp_override", "feed_act_speed", "servo_load", "parts_count", "cycletime",
      "alarm_count", "axis_quantity", "sp_load", "feed_override", "status_code"
  };
  private static final String[] ELECTMETER = {
      "vol_a", "cur_a", "powerf_a", "allenergy_a", "powera_a",
      "vol_b", "cur_b", "vol_c", "cur_c", "powerf_c"
  };
  private static final String[] TIGHTEN = {
      "torque", "angle", "torque_min", "torque_max", "torque_target",
      "angle_min", "angle_max", "batch_size", "batch_counter", "tighten_status"
  };

  private ShigSchema() {}

  public static boolean isShig(String useCase) {
    return useCase != null && USE_CASE.equalsIgnoreCase(useCase.trim());
  }

  /** Child-table / tag id. cpu-only keeps the raw host name. */
  public static String deviceId(String measurement, String hostName) {
    if (measurement == null || "cpu".equals(measurement) || columns(measurement) == null) {
      return hostName;
    }
    return measurement + "_" + hostName;
  }

  /** Super-table for a device id. Non-shig ids map to {@code cpu}. */
  public static String tableForDevice(String device) {
    if (device == null) {
      return "cpu";
    }
    for (String table : TABLES) {
      if (device.startsWith(table + "_")) {
        return table;
      }
    }
    return "cpu";
  }

  public static String[] columns(String table) {
    if ("cnc".equals(table)) {
      return CNC;
    }
    if ("electmeter".equals(table)) {
      return ELECTMETER;
    }
    if ("tighten".equals(table)) {
      return TIGHTEN;
    }
    return null;
  }

  public static String columnList(String table) {
    String[] cols = columns(table);
    if (cols == null) {
      return null;
    }
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < cols.length; i++) {
      if (i > 0) {
        sb.append(',');
      }
      sb.append(cols[i]);
    }
    return sb.toString();
  }

  public static String kaiwuColumnDefs(String table) {
    return typedList(table, " bigint not null");
  }

  public static String tdengineColumnDefs(String table) {
    return typedList(table, " BIGINT");
  }

  public static String iotdbFieldDefs(String table) {
    return typedList(table, " INT64 FIELD");
  }

  public static long[] next(String table, Random rng, int hostId, long tick) {
    if ("cnc".equals(table)) {
      return new long[] {
          80 + rng.nextInt(41),
          500 + rng.nextInt(2501),
          rng.nextInt(101),
          hostId * 1000L + tick,
          20 + rng.nextInt(161),
          rng.nextInt(4),
          3 + rng.nextInt(3),
          rng.nextInt(101),
          80 + rng.nextInt(41),
          rng.nextInt(2)
      };
    }
    if ("electmeter".equals(table)) {
      return new long[] {
          2100 + rng.nextInt(301),
          rng.nextInt(501),
          80 + rng.nextInt(21),
          hostId * 100000L + tick * 10L,
          rng.nextInt(10001),
          2100 + rng.nextInt(301),
          rng.nextInt(501),
          2100 + rng.nextInt(301),
          rng.nextInt(501),
          80 + rng.nextInt(21)
      };
    }
    if ("tighten".equals(table)) {
      return new long[] {
          50 + rng.nextInt(151),
          90 + rng.nextInt(271),
          40,
          220,
          120,
          80,
          400,
          10,
          rng.nextInt(11),
          rng.nextInt(2)
      };
    }
    throw new IllegalArgumentException("unknown shig table: " + table);
  }

  private static String typedList(String table, String suffix) {
    String[] cols = columns(table);
    if (cols == null) {
      throw new IllegalArgumentException("unknown shig table: " + table);
    }
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < cols.length; i++) {
      if (i > 0) {
        sb.append(',');
      }
      sb.append(cols[i]).append(suffix);
    }
    return sb.toString();
  }
}
