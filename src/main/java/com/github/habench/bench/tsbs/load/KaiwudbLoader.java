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
import com.github.habench.bench.util.JdbcConnectionErrors;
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
 * Java port of {@code pkg/targets/kaiwudb2.0/process_insert.go} (insert path via JDBC).
 */
public final class KaiwudbLoader implements TsbsLoader {
  private static final Logger log = LogManager.getLogger(KaiwudbLoader.class);
  private static final int MAX_RECONNECT_ATTEMPTS = 20;
  private static final long RECONNECT_BACKOFF_MS = 500L;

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

    List<TsbsLine> createBatch = new ArrayList<TsbsLine>();
    Map<String, List<String>> insertByHost = new LinkedHashMap<String, List<String>>();
    int batchSize = Math.max(1, cfg.getBatchSize());

    try (LoadConnection session = new LoadConnection(jdbc);
        BufferedReader reader = new BufferedReader(new InputStreamReader(
            new FileInputStream(dataFile), StandardCharsets.UTF_8))) {
      String line;
      while (stop.running() && (line = reader.readLine()) != null) {
        session.evictIfRequested();
        if (line.isEmpty()) {
          continue;
        }
        TsbsLine parsed = TsbsLineParser.parse(line);
        if (parsed.getSqlType() == TsbsFormat.CREATE_TABLE) {
          createBatch.add(parsed);
          if (createBatch.size() >= batchSize) {
            flushCreateBatch(cfg, session, createBatch, stop);
            createBatch.clear();
          }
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
            flushInserts(cfg, session, insertByHost, stop);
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
      if (!createBatch.isEmpty()) {
        flushCreateBatch(cfg, session, createBatch, stop);
      }
      if (!insertByHost.isEmpty()) {
        long batchStart = System.nanoTime();
        int flushed = countPendingRows(insertByHost);
        flushInserts(cfg, session, insertByHost, stop);
        TsbsAccounting.recordInserts(cfg, flushed);
        TsbsRuntime.paceAfterBatch(flushed, batchStart);
      }
    }
    long elapsedSec = Math.max(1, (System.currentTimeMillis() - started) / 1000);
    double rowRate = rowsLoaded / (double) elapsedSec;
    double metricRate = metricsLoaded / (double) elapsedSec;
    TsbsMetrics.recordRows(rowsLoaded, rowRate);
    TsbsMetrics.recordMetrics(metricsLoaded, metricRate);
    log.info("TSBS kaiwudb load done: {} rows in {}s (mean {} rows/s)",
        rowsLoaded, elapsedSec, String.format("%.1f", rowRate));
  }

  private static void createSchema(TsbsConfig cfg, JdbcEndpointManager jdbc) throws Exception {
    String db = cfg.getDbName();
    int columns = cfg.getColumns();
    try (LoadConnection session = new LoadConnection(jdbc);
        Statement stmt = session.connection().createStatement()) {
      execIgnoreExists(stmt, "CREATE TS DATABASE " + db + " PARTITION INTERVAL 1d");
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
          "CREATE TABLE %s.cpu (k_timestamp timestamp not null, %s) "
              + "TAGS (hostname char(30) not null,region char(30),datacenter char(30),"
              + "rack char(30),os char(30),arch char(30),team char(30),service char(30),"
              + "service_version char(30),service_environment char(30)) "
              + "PRIMARY TAGS(hostname)",
          db, colDefs);
      execIgnoreExists(stmt, createTable);
      if (cfg.isPartition()) {
        execIgnoreExists(stmt, String.format(
            "ALTER TABLE %s.cpu PARTITION BY HASHPOINT("
                + "PARTITION p0 VALUES FROM (0) TO (666), "
                + "PARTITION p1 VALUES FROM (666) TO (1332), "
                + "PARTITION p2 VALUES FROM (1332) TO (2000))",
            db));
      }
    }
  }

  private static void flushCreateBatch(TsbsConfig cfg, LoadConnection session, List<TsbsLine> batch,
      TsbsStopSignal stop) throws Exception {
    if (batch.isEmpty()) {
      return;
    }
    StringBuilder sql = new StringBuilder();
    sql.append("INSERT INTO ").append(cfg.getDbName())
        .append(".cpu (hostname,region,datacenter,rack,os,arch,team,service,"
            + "service_version,service_environment) VALUES ");
    for (int i = 0; i < batch.size(); i++) {
      if (i > 0) {
        sql.append(',');
      }
      sql.append(batch.get(i).getSqlPayload());
    }
    execWithReconnect(session, sql.toString(), stop);
  }

  private static void flushInserts(TsbsConfig cfg, LoadConnection session,
      Map<String, List<String>> insertByHost, TsbsStopSignal stop) throws Exception {
    if (insertByHost.isEmpty()) {
      return;
    }
    String metricCols = metricColumnList(cfg.getColumns());
    for (List<String> values : insertByHost.values()) {
      if (values.isEmpty()) {
        continue;
      }
      StringBuilder sql = new StringBuilder();
      sql.append("INSERT INTO ").append(cfg.getDbName())
          .append(".cpu (k_timestamp,").append(metricCols).append(",hostname) VALUES ");
      for (int i = 0; i < values.size(); i++) {
        if (i > 0) {
          sql.append(',');
        }
        sql.append(values.get(i));
      }
      execWithReconnect(session, sql.toString(), stop);
    }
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

  private static void execWithReconnect(LoadConnection session, String sql, TsbsStopSignal stop)
      throws Exception {
    int attempts = 0;
    while (stop.running()) {
      session.evictIfRequested();
      try {
        execOnce(session.connection(), sql);
        return;
      } catch (SQLException e) {
        if (!JdbcConnectionErrors.isConnectionError(e)) {
          throw e;
        }
        attempts++;
        log.warn("KaiwudbLoader connection lost on endpoint={}, reconnect attempt {}: {}",
            session.endpointIndex(), attempts, e.getMessage());
        session.closeConnection();
        try {
          session.reopenAfterConnectionLoss();
        } catch (Exception reopenErr) {
          if (attempts >= MAX_RECONNECT_ATTEMPTS) {
            throw reopenErr;
          }
          log.debug("KaiwudbLoader reopen backing off: {}", reopenErr.getMessage());
        }
        if (attempts >= MAX_RECONNECT_ATTEMPTS) {
          throw new IllegalStateException(
              "KaiwudbLoader reconnect failed after " + attempts + " attempt(s)", e);
        }
        Thread.sleep(RECONNECT_BACKOFF_MS);
      }
    }
    // Experiment stop/shutdown — not a reconnect failure.
    log.debug("KaiwudbLoader load stopped while reconnecting (stop signal)");
  }

  private static void execOnce(Connection conn, String sql) throws SQLException {
    long start = System.nanoTime();
    try (Statement stmt = conn.createStatement()) {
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
    log.debug("TSBS progress rows={} periodRows/s={} overallRows/s={}",
        rows, periodRowRate, overallRowRate);
  }

  /** One reusable JDBC session with HA reconnect (mirrors SysbenchWorker). */
  private static final class LoadConnection implements AutoCloseable {
    private final JdbcEndpointManager jdbc;
    private Connection conn;
    private int endpointIndex = -1;

    LoadConnection(JdbcEndpointManager jdbc) throws Exception {
      this.jdbc = jdbc;
      reopenFresh();
    }

    Connection connection() {
      return conn;
    }

    int endpointIndex() {
      return endpointIndex;
    }

    void evictIfRequested() throws Exception {
      if (TsbsRuntime.consumeReconnectRequest()) {
        log.info("KaiwudbLoader soft-reconnect: dropping JDBC session on endpoint={}",
            endpointIndex);
        closeConnection();
        // Mirror TPC-C: do not reconnectTracked — that would blacklist the current
        // (often healthy) affinity endpoint for minutes.
        reopenFresh();
      }
    }

    void closeConnection() {
      JdbcEndpointManager.closeQuietly(conn);
      conn = null;
    }

    /** Soft evacuate / first open: pick a live endpoint without blacklisting affinity. */
    void reopenFresh() throws Exception {
      closeConnection();
      JdbcEndpointManager.Opened opened = jdbc.openConnectionTracked(0);
      conn = opened.connection;
      endpointIndex = opened.endpointIndex;
      conn.setAutoCommit(true);
    }

    /** Error-driven reconnect: short-blacklist the failed endpoint and rotate. */
    void reopenAfterConnectionLoss() throws Exception {
      closeConnection();
      JdbcEndpointManager.Opened opened = endpointIndex >= 0
          ? jdbc.reconnectTracked(endpointIndex, 0)
          : jdbc.openConnectionTracked(0);
      conn = opened.connection;
      endpointIndex = opened.endpointIndex;
      conn.setAutoCommit(true);
    }

    @Override
    public void close() {
      closeConnection();
    }
  }
}
