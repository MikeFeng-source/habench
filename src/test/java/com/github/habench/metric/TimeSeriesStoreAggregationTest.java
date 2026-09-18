package com.github.habench.metric;

import static org.junit.Assert.assertEquals;

import java.util.List;

import org.junit.Test;

public class TimeSeriesStoreAggregationTest {
  @Test
  public void lastKeepsEndOfBucketForCumulative() {
    TimeSeriesStore store = new TimeSeriesStore();
    // 10s bucket; values are cumulative errors
    store.record("jdbc.driver.tx.errors", 0L, 10);
    store.record("jdbc.driver.tx.errors", 3_000_000_000L, 50);
    store.record("jdbc.driver.tx.errors", 8_000_000_000L, 78);
    store.record("jdbc.driver.tx.errors", 12_000_000_000L, 78);

    List<DataPoint> avg = store.query("jdbc.driver.tx.errors", 0, 20_000_000_000L,
        10_000_000_000L, TimeSeriesStore.Aggregation.AVG);
    List<DataPoint> last = store.query("jdbc.driver.tx.errors", 0, 20_000_000_000L,
        10_000_000_000L, TimeSeriesStore.Aggregation.LAST);

    assertEquals(2, avg.size());
    assertEquals(2, last.size());
    // first bucket: avg((10+50+78)/3)=46, last=78
    assertEquals(46.0, avg.get(0).value, 0.01);
    assertEquals(78.0, last.get(0).value, 0.01);
    assertEquals(78.0, last.get(1).value, 0.01);
  }
}
