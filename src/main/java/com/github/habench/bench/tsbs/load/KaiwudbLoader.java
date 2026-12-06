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

import com.github.habench.bench.tsbs.ShigSchema;
import com.github.habench.bench.tsbs.TsbsFormat;
import com.github.habench.bench.tsbs.TsbsLoopTimeShift;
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
import java.util.concurrent.atomic.AtomicLong;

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
    AtomicLong rowsLoaded = new AtomicLong();
    AtomicLong metricsLoaded = new AtomicLong();
    long lastReport = started;
    long lastReportRows = 0;
    int batchSize = Math.max(1, cfg.getBatchSize());
    boolean shig = ShigSchema.isShig(cfg.getUseCase());
    String cpuPrefix = "INSERT INTO " + cfg.getDbName()
        + ".cpu (k_timestamp," + metricColumnList(cfg.getColumns()) + ",hostname) VALUES ";

    try (TsbsJdbcWritePool writers = new TsbsJdbcWritePool(cfg, jdbc, stop, "");
        LoadConnection session = new LoadConnection(jdbc)) {
      boolean schemaPassDone = false;
      int loopPass = 0;
      do {
        long timeShiftMs = TsbsLoopTimeShift.shiftForLoopPass(cfg, loopPass);
        if (loopPass > 0) {
          log.info("TSBS kaiwudb loopData pass={} timeShiftMs={}", loopPass, timeShiftMs);
        }
        List<TsbsLine> createBatch = new ArrayList<TsbsLine>();
        Map<String, List<String>> insertByHost = new LinkedHashMap<String, List<String>>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
            new FileInputStream(dataFile), StandardCharsets.UTF_8))) {
          String line;
          while (stop.running() && (line = reader.readLine()) != null) {
            writers.rethrowWriterError();
            session.evictIfRequested();
            if (line.isEmpty()) {
              continue;
            }
            TsbsLine parsed = TsbsLineParser.parse(line);
            if (parsed.getSqlType() == TsbsFormat.CREATE_TABLE) {
              if (schemaPassDone) {
                continue;
              }
              createBatch.add(parsed);
              if (createBatch.size() >= batchSize) {
                flushCreateBatch(cfg, session, createBatch, stop);
                createBatch.clear();
              }
              continue;
            }
            if (parsed.getSqlType() == TsbsFormat.INSERT) {
              if (!createBatch.isEmpty()) {
                flushCreateBatch(cfg, session, createBatch, stop);
                createBatch.clear();
              }
              String bucketKey = shig
                  ? ShigSchema.tableForDevice(parsed.getDevice()) : parsed.getDevice();
              List<String> bucket = insertByHost.get(bucketKey);
              if (bucket == null) {
                bucket = new ArrayList<String>();
                insertByHost.put(bucketKey, bucket);
              }
              bucket.add(TsbsLoopTimeShift.shiftLeadingEpochMs(
                  parsed.getSqlPayload(), timeShiftMs));
              metricsLoaded.addAndGet(Math.max(0, parsed.getFieldCount() - 1));
              long rows = rowsLoaded.incrementAndGet();
              if (rows % batchSize == 0) {
                submitInserts(writers, cfg, shig, cpuPrefix, insertByHost);
                insertByHost.clear();
              }
              long now = System.currentTimeMillis();
              if (now - lastReport >= cfg.getReportingPeriodSec() * 1000L) {
                reportRates(rows, metricsLoaded.get(), now - started, now - lastReport,
                    rows - lastReportRows);
                lastReport = now;
                lastReportRows = rows;
              }
            }
          }
        }
        if (!createBatch.isEmpty()) {
          flushCreateBatch(cfg, session, createBatch, stop);
        }
        if (!insertByHost.isEmpty() && stop.running()) {
          submitInserts(writers, cfg, shig, cpuPrefix, insertByHost);
        }
        schemaPassDone = true;
        loopPass++;
      } while (cfg.isLoopData() && stop.running());
      writers.rethrowWriterError();
    }

    long totalRows = rowsLoaded.get();
    long totalMetrics = metricsLoaded.get();
    long elapsedSec = Math.max(1, (System.currentTimeMillis() - started) / 1000);
    double rowRate = totalRows / (double) elapsedSec;
    double metricRate = totalMetrics / (double) elapsedSec;
    TsbsMetrics.recordRows(totalRows, rowRate);
    TsbsMetrics.recordMetrics(totalMetrics, metricRate);
    log.info("TSBS kaiwudb load done: {} rows in {}s (mean {} rows/s, writers={}, loopData={})",
        totalRows, elapsedSec, String.format("%.1f", rowRate), cfg.getWorkers(), cfg.isLoopData());
  }

  private static void submitInserts(TsbsJdbcWritePool writers, TsbsConfig cfg, boolean shig,
      String cpuPrefix, Map<String, List<String>> insertByHost) throws Exception {
    for (Map.Entry<String, List<String>> entry : insertByHost.entrySet()) {
      List<String> values = entry.getValue();
      if (values.isEmpty()) {
        continue;
      }
      String insertPrefix = shig ? shigInsertPrefix(cfg, entry.getKey()) : cpuPrefix;
      StringBuilder sql = new StringBuilder(insertPrefix.length() + values.size() * 64);
      sql.append(insertPrefix);
      for (int i = 0; i < values.size(); i++) {
        if (i > 0) {
          sql.append(',');
        }
        sql.append(values.get(i));
      }
      writers.submit(sql.toString(), values.size());
    }
  }

  private static void createSchema(TsbsConfig cfg, JdbcEndpointManager jdbc) throws Exception {
    String db = cfg.getDbName();
    int columns = cfg.getColumns();
    try (LoadConnection session = new LoadConnection(jdbc);
        Statement stmt = session.connection().createStatement()) {
      execIgnoreExists(stmt, "CREATE TS DATABASE " + db + " PARTITION INTERVAL 1d");
      if (ShigSchema.isShig(cfg.getUseCase())) {
        for (String table : ShigSchema.TABLES) {
          String createTable = String.format(
              "CREATE TABLE %s.%s (k_timestamp timestamp not null, %s) "
                  + "TAGS (hostname char(30) not null,region char(30),datacenter char(30),"
                  + "rack char(30),os char(30),arch char(30),team char(30),service char(30),"
                  + "service_version char(30),service_environment char(30)) "
                  + "PRIMARY TAGS(hostname)",
              db, table, ShigSchema.kaiwuColumnDefs(table));
          execIgnoreExists(stmt, createTable);
          if (cfg.isPartition()) {
            execIgnoreExists(stmt, String.format(
                "ALTER TABLE %s.%s PARTITION BY HASHPOINT("
                    + "PARTITION p0 VALUES FROM (0) TO (666), "
                    + "PARTITION p1 VALUES FROM (666) TO (1332), "
                    + "PARTITION p2 VALUES FROM (1332) TO (2000))",
                db, table));
          }
        }
        return;
      }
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
    Map<String, List<TsbsLine>> byTable = new LinkedHashMap<String, List<TsbsLine>>();
    for (TsbsLine row : batch) {
      String table = ShigSchema.tableForDevice(row.getDevice());
      if (ShigSchema.columns(table) == null) {
        table = "cpu";
      }
      List<TsbsLine> rows = byTable.get(table);
      if (rows == null) {
        rows = new ArrayList<TsbsLine>();
        byTable.put(table, rows);
      }
      rows.add(row);
    }
    for (Map.Entry<String, List<TsbsLine>> entry : byTable.entrySet()) {
      StringBuilder sql = new StringBuilder();
      sql.append("INSERT INTO ").append(cfg.getDbName()).append('.').append(entry.getKey())
          .append(" (hostname,region,datacenter,rack,os,arch,team,service,"
              + "service_version,service_environment) VALUES ");
      List<TsbsLine> rows = entry.getValue();
      for (int i = 0; i < rows.size(); i++) {
        if (i > 0) {
          sql.append(',');
        }
        sql.append(rows.get(i).getSqlPayload());
      }
      execWithReconnect(session, sql.toString(), stop);
    }
  }

  private static String shigInsertPrefix(TsbsConfig cfg, String table) {
    return "INSERT INTO " + cfg.getDbName() + "." + table
        + " (k_timestamp," + ShigSchema.columnList(table) + ",hostname) VALUES ";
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
    TsbsMetrics.recordRows(rows, periodRows / periodSec);
    TsbsMetrics.recordMetrics(metrics, metrics / totalSec);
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
        reopenFresh();
      }
    }

    void closeConnection() {
      JdbcEndpointManager.closeQuietly(conn);
      conn = null;
    }

    void reopenFresh() throws Exception {
      closeConnection();
      JdbcEndpointManager.Opened opened = jdbc.openConnectionTracked(0);
      conn = opened.connection;
      endpointIndex = opened.endpointIndex;
      conn.setAutoCommit(true);
    }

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
