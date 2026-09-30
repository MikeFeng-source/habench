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

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.github.habench.control.experiment.TsbsConfig;

/**
 * Builds cpu-only TSBS query SQL (Java port of common Go tsbs query families).
 */
public final class TsbsQuerySqlBuilder {
  private static final Pattern SINGLE_GROUPBY =
      Pattern.compile("^single-groupby-(\\d+)-(\\d+)-(\\d+)$");
  private static final Pattern DOUBLE_GROUPBY =
      Pattern.compile("^double-groupby-(1|5|all)$");
  private static final Pattern CPU_MAX_ALL =
      Pattern.compile("^cpu-max-all-(\\d+)$");
  private static final Pattern HIGH_CPU =
      Pattern.compile("^high-cpu-(1|all)$");

  private TsbsQuerySqlBuilder() {}

  public static String build(TsbsConfig cfg, String table, String queryType, int index) {
    TsbsTarget target = TsbsTarget.parse(cfg.getTarget());
    TsbsSqlDialect dialect = TsbsSqlDialect.forTarget(target);
    String type = queryType == null ? "" : queryType.trim().toLowerCase(Locale.ROOT);
    String tsCol = dialect.timestampColumn();
    int columns = Math.max(10, cfg.getColumns());
    int scale = Math.max(1, cfg.getScale());

    if (type.isEmpty() || "count-all".equals(type)) {
      return "SELECT COUNT(*) FROM " + table;
    }
    if ("lastpoint".equals(type) || "last-point".equals(type)) {
      if (dialect == TsbsSqlDialect.TDENGINE) {
        return "SELECT * FROM " + table + " ORDER BY " + tsCol + " DESC LIMIT 1";
      }
      if (dialect == TsbsSqlDialect.IOTDB || dialect == TsbsSqlDialect.INFLUXDB) {
        return "SELECT * FROM " + table + " ORDER BY " + tsCol + " DESC LIMIT 1";
      }
      return "SELECT DISTINCT ON (hostname) * FROM " + table
          + " ORDER BY hostname, " + tsCol + " DESC";
    }

    Matcher single = SINGLE_GROUPBY.matcher(type);
    if (single.matches() || type.startsWith("single-groupby")) {
      int hosts = single.matches() ? Integer.parseInt(single.group(1)) : 1;
      int metrics = single.matches() ? Integer.parseInt(single.group(2)) : 1;
      int hours = single.matches() ? Integer.parseInt(single.group(3)) : 1;
      return buildSingleGroupby(cfg, table, tsCol, dialect, hosts, metrics, hours, columns, scale,
          index);
    }

    Matcher dbl = DOUBLE_GROUPBY.matcher(type);
    if (dbl.matches() || type.startsWith("double-groupby")) {
      int metrics = 1;
      if (dbl.matches()) {
        String m = dbl.group(1);
        metrics = "all".equals(m) ? columns / 10 : Integer.parseInt(m);
      }
      return buildDoubleGroupby(cfg, table, tsCol, dialect, metrics, columns);
    }

    Matcher cpuMax = CPU_MAX_ALL.matcher(type);
    if (cpuMax.matches() || type.startsWith("cpu-max")) {
      int hosts = cpuMax.matches() ? Integer.parseInt(cpuMax.group(1)) : 1;
      return buildCpuMaxAll(cfg, table, tsCol, dialect, hosts, columns, scale, index);
    }

    Matcher high = HIGH_CPU.matcher(type);
    if (high.matches() || type.startsWith("high-cpu")) {
      boolean allHosts = high.matches() && "all".equals(high.group(1));
      return buildHighCpu(cfg, table, tsCol, dialect, allHosts, columns, scale, index);
    }

    if ("groupby-orderby-limit".equals(type)) {
      return buildGroupbyOrderbyLimit(cfg, table, tsCol, dialect, columns);
    }

    return "SELECT COUNT(*) FROM " + table + " /* queryType=" + type + " i=" + index + " */";
  }

  private static String buildSingleGroupby(TsbsConfig cfg, String table, String tsCol,
      TsbsSqlDialect dialect, int hosts, int metrics, int hours, int columns, int scale,
      int index) {
    String metricList = metricSelectList(dialect, metrics, columns, "MAX");
    String hostFilter = hostInClause(hosts, scale, index);
    long[] window = timeWindowMs(cfg, hours, index);
    if (dialect == TsbsSqlDialect.TDENGINE) {
      return "SELECT " + metricList + " FROM " + table
          + " WHERE hostname IN (" + hostFilter + ")"
          + " AND " + tsCol + " >= " + window[0]
          + " AND " + tsCol + " < " + window[1];
    }
    if (dialect == TsbsSqlDialect.IOTDB) {
      // IoTDB 2.0.10 rejects GROUP BY alias; repeat DATE_BIN in GROUP BY / ORDER BY.
      String bin = "DATE_BIN(1m, " + tsCol + ")";
      return "SELECT " + bin + " AS bucket, " + metricList
          + " FROM " + table
          + " WHERE hostname IN (" + hostFilter + ")"
          + " AND " + tsCol + " >= " + window[0]
          + " AND " + tsCol + " < " + window[1]
          + " GROUP BY " + bin + " ORDER BY " + bin;
    }
    if (dialect == TsbsSqlDialect.INFLUXDB) {
      return "SELECT date_bin('1 minute', " + tsCol + ") AS bucket, " + metricList
          + " FROM " + table
          + " WHERE hostname IN (" + hostFilter + ")"
          + " AND " + tsRange(tsCol, dialect, window)
          + " GROUP BY bucket ORDER BY bucket";
    }
    // KaiwuDB / PG-wire: timestamptz column — use to_timestamp + date_trunc.
    return "SELECT date_trunc('minute', " + tsCol + ") AS bucket, " + metricList
        + " FROM " + table
        + " WHERE hostname IN (" + hostFilter + ")"
        + " AND " + tsRange(tsCol, dialect, window)
        + " GROUP BY bucket ORDER BY bucket";
  }

  private static String buildDoubleGroupby(TsbsConfig cfg, String table, String tsCol,
      TsbsSqlDialect dialect, int metrics, int columns) {
    String metricList = metricSelectList(dialect, metrics, columns, "AVG");
    long[] window = timeWindowMs(cfg, 12, 0);
    if (dialect == TsbsSqlDialect.TDENGINE) {
      return "SELECT hostname, " + metricList + " FROM " + table
          + " WHERE " + tsCol + " >= " + window[0]
          + " AND " + tsCol + " < " + window[1]
          + " GROUP BY hostname";
    }
    if (dialect == TsbsSqlDialect.IOTDB) {
      String bin = "DATE_BIN(1h, " + tsCol + ")";
      return "SELECT hostname, " + bin + " AS hour_bucket, " + metricList
          + " FROM " + table
          + " WHERE " + tsCol + " >= " + window[0]
          + " AND " + tsCol + " < " + window[1]
          + " GROUP BY hostname, " + bin + " ORDER BY hostname, " + bin;
    }
    if (dialect == TsbsSqlDialect.INFLUXDB) {
      return "SELECT hostname, date_bin('1 hour', " + tsCol + ") AS hour_bucket, " + metricList
          + " FROM " + table
          + " WHERE " + tsRange(tsCol, dialect, window)
          + " GROUP BY hostname, hour_bucket ORDER BY hostname, hour_bucket";
    }
    return "SELECT hostname, date_trunc('hour', " + tsCol + ") AS hour_bucket, " + metricList
        + " FROM " + table
        + " WHERE " + tsRange(tsCol, dialect, window)
        + " GROUP BY hostname, hour_bucket ORDER BY hostname, hour_bucket";
  }

  private static String buildCpuMaxAll(TsbsConfig cfg, String table, String tsCol,
      TsbsSqlDialect dialect, int hosts, int columns, int scale, int index) {
    String metricList = metricSelectList(dialect, columns / 10, columns, "MAX");
    String hostFilter = hostInClause(Math.max(1, hosts), scale, index);
    long[] window = timeWindowMs(cfg, 1, index);
    if (dialect == TsbsSqlDialect.TDENGINE) {
      return "SELECT " + metricList + " FROM " + table
          + " WHERE hostname IN (" + hostFilter + ")"
          + " AND " + tsCol + " >= " + window[0]
          + " AND " + tsCol + " < " + window[1];
    }
    if (dialect == TsbsSqlDialect.IOTDB) {
      String bin = "DATE_BIN(1h, " + tsCol + ")";
      return "SELECT " + bin + " AS hour_bucket, " + metricList
          + " FROM " + table
          + " WHERE hostname IN (" + hostFilter + ")"
          + " AND " + tsCol + " >= " + window[0]
          + " AND " + tsCol + " < " + window[1]
          + " GROUP BY " + bin + " ORDER BY " + bin;
    }
    if (dialect == TsbsSqlDialect.INFLUXDB) {
      return "SELECT date_bin('1 hour', " + tsCol + ") AS hour_bucket, " + metricList
          + " FROM " + table
          + " WHERE hostname IN (" + hostFilter + ")"
          + " AND " + tsRange(tsCol, dialect, window)
          + " GROUP BY hour_bucket ORDER BY hour_bucket";
    }
    return "SELECT date_trunc('hour', " + tsCol + ") AS hour_bucket, " + metricList
        + " FROM " + table
        + " WHERE hostname IN (" + hostFilter + ")"
        + " AND " + tsRange(tsCol, dialect, window)
        + " GROUP BY hour_bucket ORDER BY hour_bucket";
  }

  private static String buildHighCpu(TsbsConfig cfg, String table, String tsCol,
      TsbsSqlDialect dialect, boolean allHosts, int columns, int scale, int index) {
    String usage = dialect.primaryMetricColumn();
    long[] window = timeWindowMs(cfg, 1, index);
    StringBuilder sql = new StringBuilder();
    sql.append("SELECT * FROM ").append(table)
        .append(" WHERE ").append(usage).append(" > 90")
        .append(" AND ").append(tsRange(tsCol, dialect, window));
    if (!allHosts) {
      sql.append(" AND hostname IN (").append(hostInClause(1, scale, index)).append(')');
    }
    sql.append(" LIMIT 100");
    return sql.toString();
  }

  private static String buildGroupbyOrderbyLimit(TsbsConfig cfg, String table, String tsCol,
      TsbsSqlDialect dialect, int columns) {
    String usage = dialect.primaryMetricColumn();
    long[] window = timeWindowMs(cfg, 12, 0);
    return "SELECT hostname, MAX(" + usage + ") AS max_usage FROM " + table
        + " WHERE " + tsRange(tsCol, dialect, window)
        + " GROUP BY hostname ORDER BY max_usage DESC LIMIT 5";
  }

  /**
   * Time-window predicates. InfluxDB / KaiwuDB store TIMESTAMP/timestamptz — bare epoch ints fail.
   * TDengine / IoTDB accept epoch-ms integers.
   */
  private static String tsRange(String tsCol, TsbsSqlDialect dialect, long[] window) {
    if (dialect == TsbsSqlDialect.INFLUXDB) {
      return tsCol + " >= to_timestamp_millis(" + window[0] + ") AND " + tsCol
          + " < to_timestamp_millis(" + window[1] + ")";
    }
    if (dialect == TsbsSqlDialect.PG_LIKE) {
      // to_timestamp takes seconds (double).
      return tsCol + " >= to_timestamp(" + (window[0] / 1000.0) + ") AND " + tsCol
          + " < to_timestamp(" + (window[1] / 1000.0) + ")";
    }
    return tsCol + " >= " + window[0] + " AND " + tsCol + " < " + window[1];
  }

  private static String metricSelectList(TsbsSqlDialect dialect, int metrics, int columns,
      String agg) {
    int maxMetrics = Math.max(1, columns / 10);
    int n = Math.max(1, Math.min(metrics, maxMetrics));
    List<String> parts = new ArrayList<String>();
    for (int i = 1; i <= n; i++) {
      String col = dialect == TsbsSqlDialect.TDENGINE
          ? (i == 1 ? "usage_user" : "usage_user" + i)
          : "usage_user" + i;
      if (dialect == TsbsSqlDialect.TDENGINE && i > 1) {
        break;
      }
      parts.add(agg + "(" + col + ") AS max_" + col);
    }
    if (parts.isEmpty()) {
      parts.add(agg + "(" + dialect.primaryMetricColumn() + ") AS max_metric");
    }
    return String.join(", ", parts);
  }

  private static String hostInClause(int hosts, int scale, int index) {
    int n = Math.max(1, Math.min(hosts, scale));
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < n; i++) {
      if (i > 0) {
        sb.append(',');
      }
      int hostId = (index + i) % scale;
      sb.append('\'').append("host_").append(hostId).append('\'');
    }
    return sb.toString();
  }

  /** Inclusive start / exclusive end epoch millis for the query window. */
  static long[] timeWindowMs(TsbsConfig cfg, int hours, int index) {
    long endMs = parseEpochMs(cfg.getTimestampEnd(), System.currentTimeMillis());
    long startBound = parseEpochMs(cfg.getTimestampStart(), endMs - 3_600_000L);
    long windowMs = Math.max(1L, hours) * 3_600_000L;
    long span = Math.max(windowMs, endMs - startBound);
    long offset = (index * 60_000L) % Math.max(1L, span - windowMs + 1);
    long start = startBound + offset;
    long end = Math.min(endMs, start + windowMs);
    if (end <= start) {
      end = start + windowMs;
    }
    return new long[] {start, end};
  }

  private static long parseEpochMs(String iso, long fallback) {
    if (iso == null || iso.trim().isEmpty()) {
      return fallback;
    }
    try {
      return Instant.parse(iso.trim()).toEpochMilli();
    } catch (Exception e) {
      return fallback;
    }
  }
}
