/*
 * Copyright 2026 habench Contributors
 */
package com.github.habench.metric;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Map;

import org.junit.Before;
import org.junit.Test;

public class JdbcStatementMetricsRateTest {
  @Before
  public void setUp() {
    JdbcStatementMetrics.reset();
  }

  @Test
  public void ratesArePerSecondMatchingTpsUnits() throws Exception {
    TimeSeriesStore store = new TimeSeriesStore();
    // 100 inserts over a simulated 2s flush → 50 ops/s (same unit as TPS).
    for (int i = 0; i < 100; i++) {
      JdbcStatementMetrics.record("INSERT INTO t VALUES (1)", 1L, false, 1);
    }
    java.lang.reflect.Field f = JdbcStatementMetrics.class.getDeclaredField("lastFlushMs");
    f.setAccessible(true);
    f.setLong(null, System.currentTimeMillis() - 2000L);

    long ts = System.currentTimeMillis() * 1_000_000L;
    JdbcStatementMetrics.flushToStore(store, ts);

    Map<String, Double> latest = store.latestValues();
    assertTrue(latest.containsKey("driver.sql.insert.count"));
    double v = latest.get("driver.sql.insert.count").doubleValue();
    assertEquals(50.0, v, 1.0);
  }
}
