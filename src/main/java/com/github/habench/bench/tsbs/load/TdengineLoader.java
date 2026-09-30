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
 * Java port of {@code pkg/targets/tdengine/process.go} (cpu-only insert path via JDBC).
 */
public final class TdengineLoader implements TsbsLoader {
  private static final Logger log = LogManager.getLogger(TdengineLoader.class);
  private static final int MAX_SQL_BYTES = 900_000;
  private static final String SUPER_TABLE = "cpu";
  private static final String TAG_COLUMNS =
      "hostname,region,datacenter,rack,os,arch,team,service,service_version,service_environment";

  @Override
  public void load(File dataFile, TsbsConfig cfg, JdbcEndpointManager jdbc, TsbsStopSignal stop)
      throws Exception {
    if (cfg.getColumns() != 10) {
      throw new IllegalArgumentException(
          "TDengine TSBS load currently supports columns=10 (cpu-only); got: " + cfg.getColumns());
    }
    if (cfg.isDoCreateDb()) {
      createSchema(cfg, jdbc);
    } else {
      useDatabase(cfg, jdbc);
    }
    long started = System.currentTimeMillis();
    long rowsLoaded = 0;
    long metricsLoaded = 0;
    long lastReport = started;
    long lastReportRows = 0;

    List<TsbsLine> createBatch = new ArrayList<TsbsLine>();
    Map<String, List<String>> insertByTable = new LinkedHashMap<String, List<String>>();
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
          createBatch.add(parsed);
          if (createBatch.size() >= batchSize) {
            flushCreateBatch(cfg, jdbc, createBatch);
            createBatch.clear();
          }
          continue;
        }
        if (parsed.getSqlType() == TsbsFormat.INSERT) {
          // Child tables must exist before INSERT; create lines are often still buffered.
          if (!createBatch.isEmpty()) {
            flushCreateBatch(cfg, jdbc, createBatch);
            createBatch.clear();
          }
          List<String> bucket = insertByTable.get(parsed.getDevice());
          if (bucket == null) {
            bucket = new ArrayList<String>();
            insertByTable.put(parsed.getDevice(), bucket);
          }
          bucket.add(parsed.getSqlPayload());
          metricsLoaded += Math.max(0, parsed.getFieldCount() - 1);
          rowsLoaded++;
          if (rowsLoaded % batchSize == 0) {
            long batchStart = System.nanoTime();
            int flushed = countPendingRows(insertByTable);
            flushInserts(cfg, jdbc, insertByTable);
            TsbsAccounting.recordInserts(cfg, flushed);
            insertByTable.clear();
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
    if (!createBatch.isEmpty()) {
      flushCreateBatch(cfg, jdbc, createBatch);
    }
    if (!insertByTable.isEmpty()) {
      long batchStart = System.nanoTime();
      int flushed = countPendingRows(insertByTable);
      flushInserts(cfg, jdbc, insertByTable);
      TsbsAccounting.recordInserts(cfg, flushed);
      TsbsRuntime.paceAfterBatch(flushed, batchStart);
    }
    long elapsedSec = Math.max(1, (System.currentTimeMillis() - started) / 1000);
    double rowRate = rowsLoaded / (double) elapsedSec;
    double metricRate = metricsLoaded / (double) elapsedSec;
    TsbsMetrics.recordRows(rowsLoaded, rowRate);
    TsbsMetrics.recordMetrics(metricsLoaded, metricRate);
    log.info("TSBS TDengine load done: {} rows in {}s (mean {} rows/s)",
        rowsLoaded, elapsedSec, String.format("%.1f", rowRate));
  }

  private static void createSchema(TsbsConfig cfg, JdbcEndpointManager jdbc) throws Exception {
    String db = cfg.getDbName();
    try (Connection conn = jdbc.openConnection(); Statement stmt = conn.createStatement()) {
      // KEEP must cover historical TSBS windows (e.g. 2016); default KEEP rejects old ts.
      // IF NOT EXISTS does not raise KEEP on an existing DB — alter after create.
      execIgnoreExists(stmt,
          "CREATE DATABASE IF NOT EXISTS " + db + " KEEP 36500 PRECISION 'ms'");
      execIgnoreError(stmt, "ALTER DATABASE " + db + " KEEP 36500");
      exec(stmt, "USE " + db);
      execIgnoreExists(stmt,
          "CREATE STABLE IF NOT EXISTS " + SUPER_TABLE + " ("
              + "ts TIMESTAMP,"
              + "usage_user BIGINT,"
              + "usage_system BIGINT,"
              + "usage_idle BIGINT,"
              + "usage_nice BIGINT,"
              + "usage_iowait BIGINT,"
              + "usage_irq BIGINT,"
              + "usage_softirq BIGINT,"
              + "usage_steal BIGINT,"
              + "usage_guest BIGINT,"
              + "usage_guest_nice BIGINT"
              + ") TAGS ("
              + "hostname BINARY(30),"
              + "region BINARY(30),"
              + "datacenter BINARY(30),"
              + "rack BINARY(30),"
              + "os BINARY(30),"
              + "arch BINARY(30),"
              + "team BINARY(30),"
              + "service BINARY(30),"
              + "service_version BINARY(30),"
              + "service_environment BINARY(30)"
              + ")");
    }
  }

  private static void useDatabase(TsbsConfig cfg, JdbcEndpointManager jdbc) throws Exception {
    try (Connection conn = jdbc.openConnection(); Statement stmt = conn.createStatement()) {
      exec(stmt, "USE " + cfg.getDbName());
    }
  }

  private static void flushCreateBatch(TsbsConfig cfg, JdbcEndpointManager jdbc,
      List<TsbsLine> batch) throws Exception {
    if (batch.isEmpty()) {
      return;
    }
    // One statement per child table so IF NOT EXISTS / already-exists is per-device.
    for (TsbsLine row : batch) {
      String sql = "CREATE TABLE IF NOT EXISTS " + row.getDevice()
          + " USING " + SUPER_TABLE
          + " (" + TAG_COLUMNS + ") TAGS " + row.getSqlPayload();
      try {
        exec(cfg, jdbc, sql);
      } catch (SQLException e) {
        String msg = e.getMessage() != null ? e.getMessage().toLowerCase() : "";
        if (!msg.contains("already exists") && !msg.contains("exist")) {
          throw e;
        }
        log.debug("child table exists, skip: {}", row.getDevice());
      }
    }
  }

  private static void flushInserts(TsbsConfig cfg, JdbcEndpointManager jdbc,
      Map<String, List<String>> insertByTable) throws Exception {
    for (Map.Entry<String, List<String>> entry : insertByTable.entrySet()) {
      String table = entry.getKey();
      List<String> values = entry.getValue();
      if (values.isEmpty()) {
        continue;
      }
      String prefix = "INSERT INTO " + table + " VALUES ";
      StringBuilder sql = new StringBuilder(prefix);
      for (String tuple : values) {
        if (sql.length() > prefix.length() && sql.length() + tuple.length() > MAX_SQL_BYTES) {
          exec(cfg, jdbc, sql.toString());
          sql.setLength(0);
          sql.append(prefix);
        }
        sql.append(tuple);
      }
      if (sql.length() > prefix.length()) {
        exec(cfg, jdbc, sql.toString());
      }
    }
  }

  private static int countPendingRows(Map<String, List<String>> insertByTable) {
    int total = 0;
    for (List<String> values : insertByTable.values()) {
      total += values.size();
    }
    return total;
  }

  /**
   * Each pooled/failover connection is session-scoped: always {@code USE db} before DML/DDL.
   * (TDengine returns 0x80002616 "Database not specified" otherwise.)
   */
  private static void exec(TsbsConfig cfg, JdbcEndpointManager jdbc, String sql) throws Exception {
    long start = System.nanoTime();
    try (Connection conn = jdbc.openConnection(); Statement stmt = conn.createStatement()) {
      stmt.execute("USE " + cfg.getDbName());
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

  private static void execIgnoreError(Statement stmt, String sql) {
    try {
      exec(stmt, sql);
    } catch (SQLException e) {
      log.warn("schema step ignored: {} ({})", sql, e.getMessage());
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
    log.debug("TSBS TDengine progress rows={} periodRows/s={} overallRows/s={}",
        rows, periodRowRate, overallRowRate);
  }
}
