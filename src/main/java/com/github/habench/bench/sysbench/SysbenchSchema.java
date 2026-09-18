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

package com.github.habench.bench.sysbench;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Random;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.control.experiment.SysbenchConfig;
import com.github.habench.bench.util.JdbcConnectionResolver;
import com.github.habench.bench.util.JdbcDriverMetrics;
import com.github.habench.bench.util.JdbcEndpointManager;

public final class SysbenchSchema {
  private static final Logger log = LogManager.getLogger(SysbenchSchema.class);
  /** Rows per INSERT batch / commit (KaiwuDB/CRDB dislike huge single txns). */
  private static final int LOAD_BATCH_SIZE = 500;
  private static final int SEED_MAX_ATTEMPTS = 8;

  private SysbenchSchema() {}

  public static void prepare(JdbcEndpointManager jdbc, SysbenchConfig config) throws Exception {
    int tables = Math.max(1, config.getTables());
    JdbcDriverMetrics.setSchemaProgress(0, tables);
    try (Connection conn = JdbcConnectionResolver.open(jdbc)) {
      if (config.isRecreateSchema()) {
        conn.setAutoCommit(true);
        dropTables(conn, config);
      }
      conn.setAutoCommit(true);
      if (!tablesReady(conn, config)) {
        createTablesWithRetry(conn, config);
      } else {
        log.info("SysbenchSchema all {} tables have >={} rows; skip DDL",
            Integer.valueOf(tables), Integer.valueOf(config.getTableSize()));
      }
      for (int t = 1; t <= tables; t++) {
        seedTableWithRetry(conn, config, t);
        JdbcDriverMetrics.setSchemaProgress(t, tables);
      }
    }
  }

  private static boolean tablesReady(Connection conn, SysbenchConfig config) throws Exception {
    for (int t = 1; t <= config.getTables(); t++) {
      String table = tableName(config, t);
      try {
        if (countRows(conn, table) < config.getTableSize()) {
          return false;
        }
      } catch (SQLException e) {
        return false;
      }
    }
    return true;
  }

  private static void createTablesWithRetry(Connection conn, SysbenchConfig config)
      throws Exception {
    Exception last = null;
    for (int attempt = 1; attempt <= SEED_MAX_ATTEMPTS; attempt++) {
      try {
        createTables(conn, config);
        return;
      } catch (Exception e) {
        last = e;
        if (!isRetryableSql(e) || attempt >= SEED_MAX_ATTEMPTS) {
          throw e;
        }
        long sleepMs = Math.min(10_000L, 500L * (1L << Math.min(attempt, 4)));
        log.warn("SysbenchSchema createTables attempt {}/{} retry in {}ms: {}",
            attempt, SEED_MAX_ATTEMPTS, sleepMs, rootMessage(e));
        Thread.sleep(sleepMs);
      }
    }
    if (last != null) {
      throw last;
    }
  }

  private static void seedTableWithRetry(Connection conn, SysbenchConfig config, int tableIndex)
      throws Exception {
    String table = tableName(config, tableIndex);
    Exception last = null;
    for (int attempt = 1; attempt <= SEED_MAX_ATTEMPTS; attempt++) {
      try {
        seedTable(conn, config, tableIndex);
        return;
      } catch (Exception e) {
        last = e;
        safeRollback(conn);
        if (!isRetryableSql(e) || attempt >= SEED_MAX_ATTEMPTS) {
          throw e;
        }
        long sleepMs = Math.min(5_000L, 100L * (1L << Math.min(attempt, 5)));
        log.warn("SysbenchSchema seed {} attempt {}/{} hit retryable error, retry in {}ms: {}",
            table, attempt, SEED_MAX_ATTEMPTS, sleepMs, rootMessage(e));
        Thread.sleep(sleepMs);
      }
    }
    if (last != null) {
      throw last;
    }
  }

  private static void seedTable(Connection conn, SysbenchConfig config, int tableIndex)
      throws Exception {
    String table = tableName(config, tableIndex);
    conn.setAutoCommit(true);
    long existing = countRows(conn, table);
    if (existing >= config.getTableSize()) {
      log.info("SysbenchSchema {} already has {} rows, skip load", table, existing);
      return;
    }
    if (existing > 0) {
      log.info("SysbenchSchema {} partial rows={}, truncating before reload", table, existing);
      try (Statement st = conn.createStatement()) {
        st.executeUpdate("TRUNCATE TABLE " + table);
      }
    }
    conn.setAutoCommit(false);
    try {
      loadTable(conn, config, table);
      conn.commit();
    } catch (Exception e) {
      safeRollback(conn);
      throw e;
    } finally {
      try {
        conn.setAutoCommit(true);
      } catch (SQLException ignored) {
        /* ignore */
      }
    }
  }

  private static void dropTables(Connection conn, SysbenchConfig config) throws Exception {
    try (Statement st = conn.createStatement()) {
      for (int t = 1; t <= config.getTables(); t++) {
        st.executeUpdate("DROP TABLE IF EXISTS " + tableName(config, t));
      }
    }
  }

  private static void createTables(Connection conn, SysbenchConfig config) throws Exception {
    String ddl = "CREATE TABLE IF NOT EXISTS %s ("
        + "id INTEGER NOT NULL, k INTEGER NOT NULL DEFAULT 0, "
        + "c VARCHAR(120) NOT NULL DEFAULT '', pad VARCHAR(60) NOT NULL DEFAULT '', "
        + "PRIMARY KEY (id))";
    try (Statement st = conn.createStatement()) {
      for (int t = 1; t <= config.getTables(); t++) {
        String table = tableName(config, t);
        st.executeUpdate(String.format(ddl, table));
        ensureSecondaryIndex(conn, st, table);
      }
    }
  }

  /**
   * Secondary index on {@code k}. PostgreSQL supports {@code CREATE INDEX IF NOT EXISTS};
   * MySQL / MariaDB / TiDB / OceanBase do not — check {@code information_schema} first.
   */
  private static void ensureSecondaryIndex(Connection conn, Statement st, String table)
      throws Exception {
    String indexName = "k_" + table;
    if (isMysqlFamily(conn)) {
      if (mysqlIndexExists(conn, table, indexName)) {
        return;
      }
      st.executeUpdate("CREATE INDEX " + indexName + " ON " + table + " (k)");
      return;
    }
    st.executeUpdate("CREATE INDEX IF NOT EXISTS " + indexName + " ON " + table + " (k)");
  }

  private static boolean isMysqlFamily(Connection conn) throws Exception {
    String product = conn.getMetaData().getDatabaseProductName();
    if (product == null) {
      return false;
    }
    String p = product.toLowerCase();
    return p.contains("mysql") || p.contains("mariadb") || p.contains("tidb")
        || p.contains("oceanbase");
  }

  private static boolean mysqlIndexExists(Connection conn, String table, String indexName)
      throws Exception {
    String sql = "SELECT 1 FROM information_schema.statistics "
        + "WHERE table_schema = DATABASE() AND table_name = ? AND index_name = ? LIMIT 1";
    try (PreparedStatement ps = conn.prepareStatement(sql)) {
      ps.setString(1, table);
      ps.setString(2, indexName);
      try (ResultSet rs = ps.executeQuery()) {
        return rs.next();
      }
    }
  }

  private static long countRows(Connection conn, String table) throws Exception {
    try (Statement st = conn.createStatement();
        ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + table)) {
      rs.next();
      return rs.getLong(1);
    }
  }

  /**
   * Load rows with a commit every {@link #LOAD_BATCH_SIZE} inserts so KaiwuDB/CRDB do not
   * accumulate a multi-second write txn that fails with {@code RETRY_ASYNC_WRITE_FAILURE}.
   */
  private static void loadTable(Connection conn, SysbenchConfig config, String table)
      throws Exception {
    String sql = "INSERT INTO " + table + " (id, k, c, pad) VALUES (?, ?, ?, ?)";
    Random rnd = new Random(1970 + table.hashCode());
    int batch = LOAD_BATCH_SIZE;
    try (PreparedStatement ps = conn.prepareStatement(sql)) {
      for (int id = 1; id <= config.getTableSize(); id++) {
        ps.setInt(1, id);
        ps.setInt(2, rnd.nextInt(10000000));
        ps.setString(3, filler('c', 120, id));
        ps.setString(4, filler('p', 60, id));
        ps.addBatch();
        if (id % batch == 0) {
          ps.executeBatch();
          conn.commit();
        }
      }
      if (config.getTableSize() % batch != 0) {
        ps.executeBatch();
        conn.commit();
      }
    }
    log.info("SysbenchSchema loaded {} rows into {}", config.getTableSize(), table);
  }

  static String tableName(SysbenchConfig config, int tableIndex) {
    String prefix = config.getTablePrefix() != null ? config.getTablePrefix() : "sbtest";
    return prefix + tableIndex;
  }

  private static String filler(char ch, int len, int id) {
    StringBuilder sb = new StringBuilder(len);
    for (int i = 0; i < len; i++) {
      sb.append(ch);
    }
    sb.append(id);
    if (sb.length() > len) {
      return sb.substring(0, len);
    }
    return sb.toString();
  }

  static boolean isRetryableSql(Throwable t) {
    return com.github.habench.bench.util.JdbcConnectionErrors.isRetryableSql(t);
  }

  private static void safeRollback(Connection conn) {
    if (conn == null) {
      return;
    }
    try {
      if (!conn.getAutoCommit()) {
        conn.rollback();
      }
    } catch (SQLException ignored) {
      /* ignore */
    }
  }

  private static String rootMessage(Throwable t) {
    Throwable cur = t;
    while (cur.getCause() != null && cur.getCause() != cur) {
      cur = cur.getCause();
    }
    String msg = cur.getMessage();
    return msg != null ? msg : cur.getClass().getSimpleName();
  }
}
