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
import com.github.habench.bench.tsbs.TsbsRuntime;
import com.github.habench.bench.util.JdbcConnectionErrors;
import com.github.habench.bench.util.JdbcEndpointManager;
import com.github.habench.control.experiment.TsbsConfig;
import com.github.habench.metric.JdbcStatementMetrics;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Multi-writer JDBC insert pool for sustained TSBS HA load.
 * <p>
 * Connection / failover errors are retried for as long as the experiment stop
 * signal is running (endpoint rotate + backoff). Only non-connection SQL errors
 * fail the pool. Soft-reconnect generation is observed by every writer.
 */
public final class TsbsJdbcWritePool implements AutoCloseable {
  private static final Logger log = LogManager.getLogger(TsbsJdbcWritePool.class);
  private static final SqlBatch POISON = new SqlBatch("", 0);
  private static final long RECONNECT_BACKOFF_MS = 500L;
  private static final long RECONNECT_BACKOFF_CAP_MS = 5_000L;

  private final TsbsConfig cfg;
  private final JdbcEndpointManager jdbc;
  private final TsbsStopSignal stop;
  private final String useDbSql;
  private final int workers;
  private final BlockingQueue<SqlBatch> queue;
  private final AtomicReference<Exception> writerError = new AtomicReference<Exception>();
  private final ExecutorService pool;

  public TsbsJdbcWritePool(TsbsConfig cfg, JdbcEndpointManager jdbc, TsbsStopSignal stop,
      String useDbSql) {
    this.cfg = cfg;
    this.jdbc = jdbc;
    this.stop = stop;
    this.useDbSql = useDbSql;
    this.workers = Math.max(1, cfg.getWorkers());
    int queueCap = Math.max(workers * 4, 8);
    this.queue = new ArrayBlockingQueue<SqlBatch>(queueCap);
    this.pool = Executors.newFixedThreadPool(workers, r -> {
      Thread t = new Thread(r, "tsbs-jdbc-write");
      t.setDaemon(true);
      return t;
    });
    for (int i = 0; i < workers; i++) {
      pool.submit(new WriterTask());
    }
    log.info("TSBS JDBC write pool started writers={} queueCap={} useDb={}",
        workers, queueCap, useDbSql != null && !useDbSql.isEmpty());
  }

  public void submit(String sql, int rows) throws Exception {
    if (sql == null || sql.isEmpty() || rows <= 0) {
      return;
    }
    SqlBatch batch = new SqlBatch(sql, rows);
    while (stop.running()) {
      rethrowWriterError();
      if (queue.offer(batch, 200, TimeUnit.MILLISECONDS)) {
        return;
      }
    }
  }

  public void rethrowWriterError() throws Exception {
    Exception err = writerError.get();
    if (err != null) {
      throw err;
    }
  }

  @Override
  public void close() {
    for (int i = 0; i < workers; i++) {
      try {
        queue.put(POISON);
      } catch (InterruptedException ie) {
        Thread.currentThread().interrupt();
        break;
      }
    }
    pool.shutdown();
    try {
      if (!pool.awaitTermination(30, TimeUnit.MINUTES)) {
        pool.shutdownNow();
      }
    } catch (InterruptedException ie) {
      pool.shutdownNow();
      Thread.currentThread().interrupt();
    }
  }

  private final class WriterTask implements Runnable {
    @Override
    public void run() {
      LoadConnection session = null;
      try {
        session = new LoadConnection(jdbc, useDbSql);
        while (true) {
          SqlBatch batch = queue.take();
          if (batch == POISON) {
            return;
          }
          if (!stop.running() || writerError.get() != null) {
            continue;
          }
          long batchStart = System.nanoTime();
          try {
            execWithReconnect(session, batch.sql);
          } catch (Exception e) {
            if (JdbcConnectionErrors.isConnectionError(e) && stop.running()) {
              // Should be exhausted only if stop flipped; keep trying via reopen loop.
              log.warn("TSBS JDBC writer giving up batch after connection errors: {}",
                  shortMsg(e));
              // Re-queue once so another writer / later reconnect can finish the batch.
              queue.offer(batch);
              Thread.sleep(RECONNECT_BACKOFF_MS);
              continue;
            }
            writerError.compareAndSet(null, e);
            log.warn("TSBS JDBC write worker failed (non-connection): {}", shortMsg(e));
            continue;
          }
          TsbsAccounting.recordInserts(cfg, batch.rows);
          TsbsRuntime.paceAfterBatch(batch.rows, batchStart);
        }
      } catch (InterruptedException ie) {
        Thread.currentThread().interrupt();
      } catch (Exception e) {
        writerError.compareAndSet(null, e);
        log.warn("TSBS JDBC write worker failed: {}", shortMsg(e));
      } finally {
        if (session != null) {
          session.close();
        }
      }
    }
  }

  /**
   * Retry connection failures until success or experiment stop — do not kill the pool
   * after a fixed attempt count (HA fault windows can exceed a short reconnect budget).
   */
  private void execWithReconnect(LoadConnection session, String sql) throws Exception {
    int attempts = 0;
    while (stop.running()) {
      session.evictIfRequested();
      try {
        execOnce(session, sql);
        return;
      } catch (SQLException e) {
        if (!JdbcConnectionErrors.isConnectionError(e)) {
          throw e;
        }
        attempts++;
        // Ask sibling writers to drop sticky sessions (IoTDB/TD vnode/leader failover).
        if (attempts == 1) {
          TsbsRuntime.requestReconnect();
        }
        long backoff = Math.min(RECONNECT_BACKOFF_CAP_MS,
            RECONNECT_BACKOFF_MS * Math.min(attempts, 10));
        if (attempts == 1 || attempts % 5 == 0) {
          log.warn("TSBS JDBC writer connection lost on endpoint={}, attempt {}: {}",
              session.endpointIndex(), attempts, shortMsg(e));
        }
        session.closeConnection();
        try {
          session.reopenAfterConnectionLoss();
        } catch (Exception reopenErr) {
          log.debug("TSBS JDBC writer reopen backing off: {}", shortMsg(reopenErr));
        }
        Thread.sleep(backoff);
      }
    }
    throw new SQLException("TSBS JDBC writer stopped before batch completed (reconnect in progress)");
  }

  private void execOnce(LoadConnection session, String sql) throws SQLException {
    long start = System.nanoTime();
    try {
      Connection conn = session.connection();
      if (conn == null) {
        throw new SQLException("TSBS JDBC writer has no connection (reconnect in progress)");
      }
      try (Statement stmt = conn.createStatement()) {
        if (useDbSql != null && !useDbSql.isEmpty()) {
          stmt.execute(useDbSql);
        }
        stmt.execute(sql);
        long latencyMs = Math.max(0L, (System.nanoTime() - start) / 1_000_000L);
        int rows = stmt.getUpdateCount();
        JdbcStatementMetrics.record(sql, latencyMs, false, Math.max(0, rows),
            JdbcStatementMetrics.estimateSqlBytesIn(sql), 0L);
      }
    } catch (SQLException e) {
      long latencyMs = Math.max(0L, (System.nanoTime() - start) / 1_000_000L);
      JdbcStatementMetrics.record(sql, latencyMs, true, 0);
      throw e;
    }
  }

  private static String shortMsg(Throwable t) {
    if (t == null) {
      return "";
    }
    String m = t.getMessage();
    if (m == null) {
      return t.getClass().getSimpleName();
    }
    // Avoid dumping multi-row INSERT payloads into suite logs (breaks tee).
    int cut = m.indexOf("VALUES");
    if (cut > 0 && cut < 180) {
      return m.substring(0, cut) + "VALUES …";
    }
    return m.length() > 240 ? m.substring(0, 240) + "…" : m;
  }

  private static final class SqlBatch {
    final String sql;
    final int rows;

    SqlBatch(String sql, int rows) {
      this.sql = sql;
      this.rows = rows;
    }
  }

  private static final class LoadConnection implements AutoCloseable {
    private final JdbcEndpointManager jdbc;
    private final String useDbSql;
    private Connection conn;
    private int endpointIndex = -1;
    private long seenReconnectGeneration;

    LoadConnection(JdbcEndpointManager jdbc, String useDbSql) throws Exception {
      this.jdbc = jdbc;
      this.useDbSql = useDbSql;
      this.seenReconnectGeneration = TsbsRuntime.reconnectGeneration();
      reopenFresh();
    }

    Connection connection() {
      return conn;
    }

    int endpointIndex() {
      return endpointIndex;
    }

    void evictIfRequested() throws Exception {
      long gen = TsbsRuntime.reconnectGeneration();
      if (gen != seenReconnectGeneration) {
        seenReconnectGeneration = gen;
        log.info("TSBS JDBC writer soft-reconnect gen={}: dropping session on endpoint={}",
            gen, endpointIndex);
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
      applyUseDb();
    }

    void reopenAfterConnectionLoss() throws Exception {
      closeConnection();
      JdbcEndpointManager.Opened opened = endpointIndex >= 0
          ? jdbc.reconnectTracked(endpointIndex, 0)
          : jdbc.openConnectionTracked(0);
      conn = opened.connection;
      endpointIndex = opened.endpointIndex;
      conn.setAutoCommit(true);
      applyUseDb();
    }

    private void applyUseDb() throws SQLException {
      if (useDbSql == null || useDbSql.isEmpty() || conn == null) {
        return;
      }
      try (Statement stmt = conn.createStatement()) {
        stmt.execute(useDbSql);
      }
    }

    @Override
    public void close() {
      closeConnection();
    }
  }
}
