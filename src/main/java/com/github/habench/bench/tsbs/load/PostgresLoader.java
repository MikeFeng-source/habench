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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * TSBS cpu-only load for vanilla PostgreSQL (and PG-wire peers that accept
 * plain {@code CREATE SCHEMA}/{@code CREATE TABLE}/{@code INSERT}).
 *
 * <p>Reuses the kaiwudb2.0 line format; tag {@code CREATE_TABLE} lines are skipped
 * (hostname is carried on each insert row).
 */
public final class PostgresLoader implements TsbsLoader {
  private static final Logger log = LogManager.getLogger(PostgresLoader.class);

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

    Map<String, List<String>> insertByHost = new LinkedHashMap<String, List<String>>();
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
          continue;
        }
        if (parsed.getSqlType() == TsbsFormat.INSERT) {
          List<String> bucket = insertByHost.get(parsed.getDevice());
          if (bucket == null) {
            bucket = new ArrayList<String>();
            insertByHost.put(parsed.getDevice(), bucket);
          }
          bucket.add(parsed.getSqlPayload());
          metricsLoaded += Math.max(0, parsed.getFieldCount() - 1);
          rowsLoaded++;
          if (rowsLoaded % batchSize == 0) {
            long batchStart = System.nanoTime();
            int flushed = countPendingRows(insertByHost);
            flushInserts(cfg, jdbc, insertByHost);
            TsbsAccounting.recordInserts(cfg, flushed);
            insertByHost.clear();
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
    if (!insertByHost.isEmpty()) {
      long batchStart = System.nanoTime();
      int flushed = countPendingRows(insertByHost);
      flushInserts(cfg, jdbc, insertByHost);
      TsbsAccounting.recordInserts(cfg, flushed);
      TsbsRuntime.paceAfterBatch(flushed, batchStart);
    }
    long elapsedSec = Math.max(1, (System.currentTimeMillis() - started) / 1000);
    double rowRate = rowsLoaded / (double) elapsedSec;
    double metricRate = metricsLoaded / (double) elapsedSec;
    TsbsMetrics.recordRows(rowsLoaded, rowRate);
    TsbsMetrics.recordMetrics(metricsLoaded, metricRate);
    log.info("TSBS postgresql load done: {} rows in {}s (mean {} rows/s)",
        rowsLoaded, elapsedSec, String.format("%.1f", rowRate));
  }

  private static void createSchema(TsbsConfig cfg, JdbcEndpointManager jdbc) throws Exception {
    String schema = schemaName(cfg);
    int columns = cfg.getColumns();
    try (Connection conn = jdbc.openConnection(); Statement stmt = conn.createStatement()) {
      execIgnoreExists(stmt, "CREATE SCHEMA IF NOT EXISTS " + schema);
      StringBuilder colDefs = new StringBuilder();
      for (int i = 1; i <= columns / 10; i++) {
        if (i > 1) {
          colDefs.append(", ");
        }
        colDefs.append(String.format(
            "usage_user%d bigint not null,usage_system%d bigint not null,"
                + "usage_idle%d bigint not null,usage_nice%d bigint not null,"
                + "usage_iowait%d bigint not null,usage_irq%d bigint not null,"
                + "usage_softirq%d bigint not null,usage_steal%d bigint not null,"
                + "usage_guest%d bigint not null,usage_guest_nice%d bigint not null",
            i, i, i, i, i, i, i, i, i, i));
      }
      String createTable = String.format(
          "CREATE TABLE IF NOT EXISTS %s.cpu ("
              + "k_timestamp bigint not null, %s, hostname text not null)",
          schema, colDefs);
      execIgnoreExists(stmt, createTable);
    }
  }

  private static void flushInserts(TsbsConfig cfg, JdbcEndpointManager jdbc,
      Map<String, List<String>> insertByHost) throws Exception {
    if (insertByHost.isEmpty()) {
      return;
    }
    String metricCols = metricColumnList(cfg.getColumns());
    String table = schemaName(cfg) + ".cpu";
    for (List<String> values : insertByHost.values()) {
      if (values.isEmpty()) {
        continue;
      }
      StringBuilder sql = new StringBuilder();
      sql.append("INSERT INTO ").append(table)
          .append(" (k_timestamp,").append(metricCols).append(",hostname) VALUES ");
      for (int i = 0; i < values.size(); i++) {
        if (i > 0) {
          sql.append(',');
        }
        sql.append(values.get(i));
      }
      exec(jdbc, sql.toString());
    }
  }

  private static String schemaName(TsbsConfig cfg) {
    String db = cfg.getDbName();
    return db != null && !db.trim().isEmpty() ? db.trim() : "benchmark";
  }

  private static int countPendingRows(Map<String, List<String>> insertByHost) {
    int total = 0;
    for (List<String> values : insertByHost.values()) {
      total += values.size();
    }
    return total;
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

  private static void exec(JdbcEndpointManager jdbc, String sql) throws Exception {
    long start = System.nanoTime();
    try (Connection conn = jdbc.openConnection(); Statement stmt = conn.createStatement()) {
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
      if (!msg.contains("already exists")) {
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
    double periodRowRate = periodRows / periodSec;
    double overallRowRate = rows / totalSec;
    double overallMetricRate = metrics / totalSec;
    TsbsMetrics.recordRows(rows, periodRowRate);
    TsbsMetrics.recordMetrics(metrics, overallMetricRate);
    log.debug("TSBS postgresql progress rows={} periodRows/s={} overallRows/s={}",
        rows, periodRowRate, overallRowRate);
  }
}
