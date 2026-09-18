package com.github.habench.bench.util;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import com.github.habench.metric.JdbcStatementMetrics;

public final class JdbcStatementHelper {
  private JdbcStatementHelper() {}

  public static ResultSet executeQuery(PreparedStatement ps, String sql) throws SQLException {
    long start = System.nanoTime();
    try {
      ResultSet rs = ps.executeQuery();
      return RowCountingResultSet.wrap(rs, sql, start);
    } catch (SQLException e) {
      recordErr(sql, start);
      throw e;
    }
  }

  public static int executeUpdate(PreparedStatement ps, String sql) throws SQLException {
    long start = System.nanoTime();
    try {
      int rows = ps.executeUpdate();
      recordOk(sql, start, rows, 8L);
      return rows;
    } catch (SQLException e) {
      recordErr(sql, start);
      throw e;
    }
  }

  public static int[] executeBatch(PreparedStatement ps, String sql) throws SQLException {
    long start = System.nanoTime();
    try {
      int[] rc = ps.executeBatch();
      int rows = 0;
      if (rc != null) {
        for (int n : rc) {
          if (n > 0) {
            rows += n;
          }
        }
      }
      recordOk(sql, start, rows, Math.max(8L, rows * 8L));
      return rc;
    } catch (SQLException e) {
      recordErr(sql, start);
      throw e;
    }
  }

  static void recordQueryComplete(String sql, long startNanos, int rows, long bytesOut) {
    recordOk(sql, startNanos, rows, bytesOut);
  }

  private static void recordOk(String sql, long startNanos, int rows, long bytesOut) {
    long latencyMs = Math.max(0L, (System.nanoTime() - startNanos) / 1_000_000L);
    long bytesIn = JdbcStatementMetrics.estimateSqlBytesIn(sql);
    JdbcStatementMetrics.record(sql, latencyMs, false, rows, bytesIn, bytesOut);
  }

  private static void recordErr(String sql, long startNanos) {
    long latencyMs = Math.max(0L, (System.nanoTime() - startNanos) / 1_000_000L);
    JdbcStatementMetrics.record(sql, latencyMs, true, 0);
  }
}
