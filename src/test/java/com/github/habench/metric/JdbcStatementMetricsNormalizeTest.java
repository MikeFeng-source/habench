/*
 * Copyright 2026 habench Contributors
 */
package com.github.habench.metric;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.Before;
import org.junit.Test;

public class JdbcStatementMetricsNormalizeTest {
  @Before
  public void setUp() {
    JdbcStatementMetrics.reset();
  }

  @Test
  public void bulkInsertLiteralsCollapseToOneFingerprint() {
    for (int i = 0; i < 500; i++) {
      String sql = "INSERT INTO bench.cpu (k_timestamp,usage_user,hostname) VALUES "
          + "(to_timestamp(" + (1_700_000_000L + i) + "), " + (i % 100) + ".5, 'host"
          + (i % 50) + "')";
      JdbcStatementMetrics.record(sql, 1L, false, 1);
    }
    assertEquals(1, JdbcStatementMetrics.distinctSqlCount());
    List<Map<String, Object>> rows = JdbcStatementMetrics.snapshotRows();
    assertEquals(1, rows.size());
    assertEquals(500L, ((Number) rows.get(0).get("count")).longValue());
    String query = String.valueOf(rows.get(0).get("query"));
    assertTrue(query.contains("?"));
    assertTrue(!query.contains("host0"));
  }

  @Test
  public void snapshotRowsHonorsLimit() {
    for (int i = 0; i < 10; i++) {
      // Different shapes (table name) so fingerprints stay distinct after literal collapse.
      JdbcStatementMetrics.record("SELECT * FROM t" + i + " WHERE id = 1", i + 1L, false, 1);
    }
    assertEquals(10, JdbcStatementMetrics.distinctSqlCount());
    assertEquals(3, JdbcStatementMetrics.snapshotRows(3).size());
  }
}
