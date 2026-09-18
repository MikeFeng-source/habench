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

package com.github.habench.bench.tsbs.load;

import com.github.habench.bench.tsbs.TsbsAccounting;
import com.github.habench.bench.tsbs.TsbsFormat;
import com.github.habench.bench.tsbs.TsbsRuntime;
import com.github.habench.bench.tsbs.model.TsbsLine;
import com.github.habench.bench.tsbs.model.TsbsLineParser;
import com.github.habench.bench.util.JdbcEndpointManager;
import com.github.habench.control.experiment.TsbsConfig;
import com.github.habench.metric.TsbsMetrics;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** TSBS cpu-only load for InfluxDB 3.x SQL ({@code INSERT INTO cpu ...}). */
public final class InfluxdbLoader implements TsbsLoader {
  private static final Logger log = LogManager.getLogger(InfluxdbLoader.class);
  private static final String TABLE = "cpu";

  @Override
  public void load(File dataFile, TsbsConfig cfg, JdbcEndpointManager jdbc, TsbsStopSignal stop)
      throws Exception {
    if (cfg.isDoCreateDb()) {
      createSchema(cfg, jdbc);
    }
    long started = System.currentTimeMillis();
    long rowsLoaded = 0;
    long metricsLoaded = 0;
    long lastReport = started;
    long lastReportRows = 0;

    Map<String, String> tagsByDevice = new HashMap<String, String>();
    List<String> pendingValues = new ArrayList<String>();
    int batchSize = Math.max(1, cfg.getBatchSize());

    try (BufferedReader reader = new BufferedReader(new InputStreamReader(
        new FileInputStream(dataFile), StandardCharsets.UTF_8))) {
      String line;
      while (stop.running() && (line = reader.readLine()) != null) {
        if (line.isEmpty()) {
          continue;
        }
        TsbsLine parsed = TsbsLineParser.parse(line);
        if (parsed.getSqlType() == TsbsFormat.CREATE_TABLE) {
          tagsByDevice.put(parsed.getDevice(), parsed.getSqlPayload());
          continue;
        }
        if (parsed.getSqlType() == TsbsFormat.INSERT) {
          String tags = tagsByDevice.get(parsed.getDevice());
          if (tags == null) {
            tags = "('host_0','','','','','','','','','')";
          }
          pendingValues.add(IotdbLoader.buildValueTuple(parsed.getSqlPayload(), tags));
          metricsLoaded += Math.max(0, parsed.getFieldCount() - 1);
          rowsLoaded++;
          if (rowsLoaded % batchSize == 0) {
            long batchStart = System.nanoTime();
            int flushed = pendingValues.size();
            flushInserts(cfg, jdbc, pendingValues);
            TsbsAccounting.recordInserts(cfg, flushed);
            pendingValues.clear();
            TsbsRuntime.paceAfterBatch(flushed, batchStart);
          }
        }
        long now = System.currentTimeMillis();
        if (now - lastReport >= cfg.getReportingPeriodSec() * 1000L) {
          reportRates(rowsLoaded, metricsLoaded, now - started, now - lastReport,
              rowsLoaded - lastReportRows);
          lastReport = now;
          lastReportRows = rowsLoaded;
        }
      }
    }
    if (!pendingValues.isEmpty()) {
      long batchStart = System.nanoTime();
      int flushed = pendingValues.size();
      flushInserts(cfg, jdbc, pendingValues);
      TsbsAccounting.recordInserts(cfg, flushed);
      TsbsRuntime.paceAfterBatch(flushed, batchStart);
    }
    long elapsedSec = Math.max(1, (System.currentTimeMillis() - started) / 1000);
    double rowRate = rowsLoaded / (double) elapsedSec;
    double metricRate = metricsLoaded / (double) elapsedSec;
    TsbsMetrics.recordRows(rowsLoaded, rowRate);
    TsbsMetrics.recordMetrics(metricsLoaded, metricRate);
    log.info("TSBS InfluxDB load done: {} rows in {}s (mean {} rows/s)",
        rowsLoaded, elapsedSec, String.format("%.1f", rowRate));
  }

  private static void createSchema(TsbsConfig cfg, JdbcEndpointManager jdbc) throws Exception {
    String db = cfg.getDbName();
    int columns = cfg.getColumns();
    StringBuilder ddl = new StringBuilder();
    ddl.append("CREATE TABLE IF NOT EXISTS ").append(TABLE).append(" (");
    ddl.append("time TIMESTAMP NOT NULL, ");
    ddl.append("hostname STRING, region STRING, datacenter STRING, rack STRING, ");
    ddl.append("os STRING, arch STRING, team STRING, service STRING, ");
    ddl.append("service_version STRING, service_environment STRING");
    for (int i = 1; i <= columns / 10; i++) {
      ddl.append(String.format(
          ", usage_user%d BIGINT, usage_system%d BIGINT, usage_idle%d BIGINT,"
              + " usage_nice%d BIGINT, usage_iowait%d BIGINT, usage_irq%d BIGINT,"
              + " usage_softirq%d BIGINT, usage_steal%d BIGINT, usage_guest%d BIGINT,"
              + " usage_guest_nice%d BIGINT",
          i, i, i, i, i, i, i, i, i, i));
    }
    ddl.append(')');
    InfluxSqlExecutor.execSql(jdbc.getEndpoints(), db, ddl.toString());
  }

  private static void flushInserts(TsbsConfig cfg, JdbcEndpointManager jdbc, List<String> values)
      throws Exception {
    if (values.isEmpty()) {
      return;
    }
    String metricCols = metricColumnList(cfg.getColumns());
    String tagCols = "hostname,region,datacenter,rack,os,arch,team,service,"
        + "service_version,service_environment";
    StringBuilder sql = new StringBuilder();
    sql.append("INSERT INTO ").append(TABLE).append(" (time,").append(metricCols)
        .append(',').append(tagCols).append(") VALUES ");
    for (int i = 0; i < values.size(); i++) {
      if (i > 0) {
        sql.append(',');
      }
      sql.append(toInfluxValues(values.get(i)));
    }
    InfluxSqlExecutor.execSql(jdbc.getEndpoints(), cfg.getDbName(), sql.toString());
  }

  /** Wrap epoch-ms first column as Influx timestamp literal. */
  public static String toInfluxValues(String tuple) {
    String inner = tuple.trim();
    if (!inner.startsWith("(") || !inner.endsWith(")")) {
      return tuple;
    }
    inner = inner.substring(1, inner.length() - 1);
    int comma = inner.indexOf(',');
    if (comma < 0) {
      return tuple;
    }
    String ts = inner.substring(0, comma).trim();
    String rest = inner.substring(comma + 1);
    return "(to_timestamp_millis(" + ts + ")," + rest + ")";
  }

  private static String metricColumnList(int columns) {
    StringBuilder cols = new StringBuilder();
    for (int i = 1; i <= columns / 10; i++) {
      if (i > 1) {
        cols.append(',');
      }
      cols.append(String.format(
          "usage_user%d,usage_system%d,usage_idle%d,usage_nice%d,usage_iowait%d,"
              + "usage_irq%d,usage_softirq%d,usage_steal%d,usage_guest%d,usage_guest_nice%d",
          i, i, i, i, i, i, i, i, i, i));
    }
    return cols.toString();
  }

  private static void reportRates(long rows, long metrics, long elapsedMs, long periodMs,
      long periodRows) {
    double periodSec = Math.max(1.0, periodMs / 1000.0);
    double totalSec = Math.max(1.0, elapsedMs / 1000.0);
    TsbsMetrics.recordRows(rows, periodRows / periodSec);
    TsbsMetrics.recordMetrics(metrics, metrics / totalSec);
  }
}
