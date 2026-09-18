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
import com.github.habench.metric.JdbcStatementMetrics;
import com.github.habench.metric.TsbsMetrics;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** TSBS cpu-only load for Apache IoTDB table-model SQL ({@code INSERT INTO cpu ...}). */
public final class IotdbLoader implements TsbsLoader {
  private static final Logger log = LogManager.getLogger(IotdbLoader.class);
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
          pendingValues.add(buildValueTuple(parsed.getSqlPayload(), tags));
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
    log.info("TSBS IoTDB load done: {} rows in {}s (mean {} rows/s)",
        rowsLoaded, elapsedSec, String.format("%.1f", rowRate));
  }

  /** KaiwuDB insert payload ends with hostname; IoTDB needs tag tuple before metrics. */
  public static String buildValueTuple(String insertPayload, String tagTuple) {
    String payload = insertPayload.trim();
    if (!payload.startsWith("(") || !payload.endsWith(")")) {
      return payload;
    }
    String inner = payload.substring(1, payload.length() - 1);
    int lastComma = inner.lastIndexOf(',');
    if (lastComma < 0) {
      return payload;
    }
    String metrics = inner.substring(0, lastComma);
    String tags = tagTuple.trim();
    if (tags.startsWith("(") && tags.endsWith(")")) {
      tags = tags.substring(1, tags.length() - 1);
    }
    return "(" + metrics + "," + tags + ")";
  }

  private static void createSchema(TsbsConfig cfg, JdbcEndpointManager jdbc) throws Exception {
    String db = cfg.getDbName();
    int columns = cfg.getColumns();
    try (Connection conn = jdbc.openConnection(); Statement stmt = conn.createStatement()) {
      execIgnoreExists(stmt, "CREATE DATABASE IF NOT EXISTS " + db);
      exec(stmt, "USE " + db);
      StringBuilder fieldDefs = new StringBuilder();
      fieldDefs.append("hostname STRING TAG, region STRING TAG, datacenter STRING TAG, "
          + "rack STRING TAG, os STRING TAG, arch STRING TAG, team STRING TAG, "
          + "service STRING TAG, service_version STRING TAG, service_environment STRING TAG");
      for (int i = 1; i <= columns / 10; i++) {
        fieldDefs.append(String.format(
            ", usage_user%d INT64 FIELD, usage_system%d INT64 FIELD, usage_idle%d INT64 FIELD,"
                + " usage_nice%d INT64 FIELD, usage_iowait%d INT64 FIELD, usage_irq%d INT64 FIELD,"
                + " usage_softirq%d INT64 FIELD, usage_steal%d INT64 FIELD,"
                + " usage_guest%d INT64 FIELD, usage_guest_nice%d INT64 FIELD",
            i, i, i, i, i, i, i, i, i, i));
      }
      execIgnoreExists(stmt, "CREATE TABLE IF NOT EXISTS " + TABLE + " (" + fieldDefs + ")");
    }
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
    sql.append("INSERT INTO ").append(TABLE).append("(time,").append(metricCols)
        .append(',').append(tagCols).append(") VALUES ");
    for (int i = 0; i < values.size(); i++) {
      if (i > 0) {
        sql.append(',');
      }
      sql.append(values.get(i));
    }
    exec(cfg, jdbc, sql.toString());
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

  private static void exec(TsbsConfig cfg, JdbcEndpointManager jdbc, String sql) throws Exception {
    long start = System.nanoTime();
    try (Connection conn = jdbc.openConnection(); Statement stmt = conn.createStatement()) {
      exec(stmt, "USE " + cfg.getDbName());
      stmt.execute(sql);
      long latencyMs = Math.max(0L, (System.nanoTime() - start) / 1_000_000L);
      int rows = stmt.getUpdateCount();
      JdbcStatementMetrics.record(sql, latencyMs, false, Math.max(0, rows),
          JdbcStatementMetrics.estimateSqlBytesIn(sql), 0L);
    } catch (SQLException e) {
      long latencyMs = Math.max(0L, (System.nanoTime() - start) / 1_000_000L);
      JdbcStatementMetrics.record(sql, latencyMs, true, 0);
      throw e;
    }
  }

  private static void exec(Statement stmt, String sql) throws SQLException {
    long start = System.nanoTime();
    stmt.execute(sql);
    long latencyMs = Math.max(0L, (System.nanoTime() - start) / 1_000_000L);
    int rows = stmt.getUpdateCount();
    JdbcStatementMetrics.record(sql, latencyMs, false, Math.max(0, rows),
        JdbcStatementMetrics.estimateSqlBytesIn(sql), 0L);
  }

  private static void execIgnoreExists(Statement stmt, String sql) throws SQLException {
    long start = System.nanoTime();
    try {
      stmt.execute(sql);
      long latencyMs = Math.max(0L, (System.nanoTime() - start) / 1_000_000L);
      int rows = stmt.getUpdateCount();
      JdbcStatementMetrics.record(sql, latencyMs, false, Math.max(0, rows),
          JdbcStatementMetrics.estimateSqlBytesIn(sql), 0L);
    } catch (SQLException e) {
      String msg = e.getMessage() != null ? e.getMessage().toLowerCase() : "";
      if (!msg.contains("already exists") && !msg.contains("exist")) {
        long latencyMs = Math.max(0L, (System.nanoTime() - start) / 1_000_000L);
        JdbcStatementMetrics.record(sql, latencyMs, true, 0);
        throw e;
      }
      log.debug("schema step skipped (exists): {}", sql);
    }
  }

  private static void reportRates(long rows, long metrics, long elapsedMs, long periodMs,
      long periodRows) {
    double periodSec = Math.max(1.0, periodMs / 1000.0);
    double totalSec = Math.max(1.0, elapsedMs / 1000.0);
    TsbsMetrics.recordRows(rows, periodRows / periodSec);
    TsbsMetrics.recordMetrics(metrics, metrics / totalSec);
  }
}
