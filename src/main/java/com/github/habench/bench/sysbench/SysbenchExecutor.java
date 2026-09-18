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
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import com.github.habench.control.experiment.SysbenchConfig;
import com.github.habench.control.verify.HaInsertAccounting;
import com.github.habench.bench.util.JdbcStatementHelper;

/**
 * Per-worker sysbench executor. PreparedStatements are cached for the current
 * JDBC connection (classic sysbench pattern) so MySQL {@code useServerPrepStmts}
 * does not re-PREPARE on every op — URL {@code cachePrepStmts} alone is weak when
 * statements are created and closed each call.
 */
public final class SysbenchExecutor {
  private final SysbenchConfig config;
  private final Random rnd;
  private Connection boundConn;
  private final Map<String, PreparedStatement> statements = new HashMap<String, PreparedStatement>();

  public SysbenchExecutor(SysbenchConfig config, long seed) {
    this.config = config;
    this.rnd = new Random(seed);
  }

  /** Drop cached statements (call when the worker connection is closed/replaced). */
  public void clearStatements() {
    for (PreparedStatement ps : statements.values()) {
      try {
        if (ps != null && !ps.isClosed()) {
          ps.close();
        }
      } catch (SQLException ignored) {
        /* ignore */
      }
    }
    statements.clear();
    boundConn = null;
  }

  public void execute(Connection conn, SysbenchTransactionType type) throws Exception {
    bindConnection(conn);
    int table = rnd.nextInt(config.getTables()) + 1;
    String tableName = SysbenchSchema.tableName(config, table);
    int tableSize = config.getTableSize();
    int id = rnd.nextInt(tableSize) + 1;
    int range = Math.min(config.getRangeSize(), tableSize);
    int id2 = Math.min(tableSize, id + range - 1);

    switch (type) {
      case POINT_SELECT:
        pointSelect(tableName, id);
        break;
      case SIMPLE_RANGE:
        simpleRange(tableName, id, id2);
        break;
      case SUM_RANGE:
        sumRange(tableName, id, id2);
        break;
      case ORDER_RANGE:
        orderRange(tableName, id, id2);
        break;
      case DISTINCT_RANGE:
        distinctRange(tableName, id, id2);
        break;
      case INDEX_UPDATE:
        indexUpdate(tableName, id);
        break;
      case NON_INDEX_UPDATE:
        nonIndexUpdate(tableName, id);
        break;
      case DELETE:
        deleteRow(tableName, id);
        break;
      case INSERT:
        insertRow(tableName, table);
        break;
      default:
        pointSelect(tableName, id);
    }
  }

  private void bindConnection(Connection conn) throws SQLException {
    if (conn == null) {
      throw new SQLException("sysbench connection is null");
    }
    if (conn != boundConn) {
      clearStatements();
      boundConn = conn;
    }
  }

  private PreparedStatement stmt(String sql) throws SQLException {
    PreparedStatement ps = statements.get(sql);
    if (ps == null || ps.isClosed()) {
      ps = boundConn.prepareStatement(sql);
      statements.put(sql, ps);
    }
    return ps;
  }

  private void pointSelect(String table, int id) throws Exception {
    String sql = "SELECT c FROM " + table + " WHERE id = ?";
    PreparedStatement ps = stmt(sql);
    ps.setInt(1, id);
    try (ResultSet rs = JdbcStatementHelper.executeQuery(ps, sql)) {
      if (rs.next()) {
        rs.getString(1);
      }
    }
  }

  private void simpleRange(String table, int id, int id2) throws Exception {
    String sql = "SELECT c FROM " + table + " WHERE id BETWEEN ? AND ?";
    PreparedStatement ps = stmt(sql);
    ps.setInt(1, id);
    ps.setInt(2, id2);
    try (ResultSet rs = JdbcStatementHelper.executeQuery(ps, sql)) {
      while (rs.next()) {
        rs.getString(1);
      }
    }
  }

  private void sumRange(String table, int id, int id2) throws Exception {
    String sql = "SELECT SUM(k) FROM " + table + " WHERE id BETWEEN ? AND ?";
    PreparedStatement ps = stmt(sql);
    ps.setInt(1, id);
    ps.setInt(2, id2);
    try (ResultSet rs = JdbcStatementHelper.executeQuery(ps, sql)) {
      if (rs.next()) {
        rs.getLong(1);
      }
    }
  }

  private void orderRange(String table, int id, int id2) throws Exception {
    String sql = "SELECT c FROM " + table + " WHERE id BETWEEN ? AND ? ORDER BY c";
    PreparedStatement ps = stmt(sql);
    ps.setInt(1, id);
    ps.setInt(2, id2);
    try (ResultSet rs = JdbcStatementHelper.executeQuery(ps, sql)) {
      while (rs.next()) {
        rs.getString(1);
      }
    }
  }

  private void distinctRange(String table, int id, int id2) throws Exception {
    String sql = "SELECT DISTINCT c FROM " + table + " WHERE id BETWEEN ? AND ?";
    PreparedStatement ps = stmt(sql);
    ps.setInt(1, id);
    ps.setInt(2, id2);
    try (ResultSet rs = JdbcStatementHelper.executeQuery(ps, sql)) {
      while (rs.next()) {
        rs.getString(1);
      }
    }
  }

  private void indexUpdate(String table, int id) throws Exception {
    String sql = "UPDATE " + table + " SET k = k + 1 WHERE id = ?";
    PreparedStatement ps = stmt(sql);
    ps.setInt(1, id);
    JdbcStatementHelper.executeUpdate(ps, sql);
  }

  private void nonIndexUpdate(String table, int id) throws Exception {
    String sql = "UPDATE " + table + " SET c = ? WHERE id = ?";
    PreparedStatement ps = stmt(sql);
    ps.setString(1, filler('X', 120, id));
    ps.setInt(2, id);
    JdbcStatementHelper.executeUpdate(ps, sql);
  }

  private void deleteRow(String table, int id) throws Exception {
    String sql = "DELETE FROM " + table + " WHERE id = ?";
    PreparedStatement ps = stmt(sql);
    ps.setInt(1, id);
    int deleted = JdbcStatementHelper.executeUpdate(ps, sql);
    if (deleted == 0) {
      insertRow(table, extractTableIndex(table));
    }
  }

  private void insertRow(String table, int tableIndex) throws Exception {
    String sql = "INSERT INTO " + table + " (id, k, c, pad) VALUES (?, ?, ?, ?)";
    int newId = SysbenchRuntime.nextInsertId(config, table);
    PreparedStatement ps = stmt(sql);
    ps.setInt(1, newId);
    ps.setInt(2, rnd.nextInt(10000000));
    ps.setString(3, filler('c', 120, newId));
    ps.setString(4, filler('p', 60, newId));
    JdbcStatementHelper.executeUpdate(ps, sql);
    HaInsertAccounting.recordInsert(table);
  }

  private int extractTableIndex(String table) {
    String prefix = config.getTablePrefix() != null ? config.getTablePrefix() : "sbtest";
    if (table.startsWith(prefix)) {
      try {
        return Integer.parseInt(table.substring(prefix.length()));
      } catch (NumberFormatException e) {
        return 1;
      }
    }
    return 1;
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
}
