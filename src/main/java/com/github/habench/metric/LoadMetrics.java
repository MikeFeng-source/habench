package com.github.habench.metric;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * LoadData phase metrics for the self-contained UI.
 */
public final class LoadMetrics {
  private static volatile String phase = "INIT";
  private static volatile int targetWarehouses = 0;
  private static volatile int loadWorkers = 0;
  private static final AtomicInteger warehousesCompleted = new AtomicInteger();
  private static final AtomicLong insertsTotal = new AtomicLong();
  private static volatile long lastFlushInserts = 0;
  private static volatile long lastFlushMs = 0;
  private static volatile double insertsPerSec = 0;

  private LoadMetrics() {}

  public static void init(int warehouses, int workers) {
    targetWarehouses = warehouses;
    loadWorkers = workers;
    warehousesCompleted.set(0);
    insertsTotal.set(0);
    lastFlushInserts = 0;
    lastFlushMs = System.currentTimeMillis();
    insertsPerSec = 0;
    phase = "LOADING";
  }

  public static void setPhase(String newPhase) {
    phase = newPhase;
  }

  public static void recordExecute() {
    insertsTotal.incrementAndGet();
  }

  public static void recordExecuteBatch(int[] results) {
    if (results != null) {
      insertsTotal.addAndGet(results.length);
    }
  }

  public static void warehouseCompleted() {
    warehousesCompleted.incrementAndGet();
  }

  public static void flushToStore(TimeSeriesStore store, long timestampNanos) {
    long total = insertsTotal.get();
    long nowMs = System.currentTimeMillis();
    if (lastFlushInserts > 0 && lastFlushMs > 0) {
      double elapsedSec = Math.max(0.001, (nowMs - lastFlushMs) / 1000.0);
      insertsPerSec = MetricFormat.round1((total - lastFlushInserts) / elapsedSec);
    }
    lastFlushInserts = total;
    lastFlushMs = nowMs;

    store.record("bmsql.load.inserts.total", timestampNanos, total);
    store.record("bmsql.load.inserts.per_sec", timestampNanos, MetricFormat.round1(insertsPerSec));
    store.record("bmsql.load.warehouses.completed", timestampNanos, warehousesCompleted.get());
    store.record("bmsql.load.warehouses.target", timestampNanos, targetWarehouses);
    store.record("bmsql.load.workers", timestampNanos, loadWorkers);
  }

  public static Map<String, Object> snapshot() {
    LinkedHashMap<String, Object> snap = new LinkedHashMap<String, Object>();
    snap.put("mode", "LOAD");
    snap.put("phase", phase);
    snap.put("warehouses", targetWarehouses);
    snap.put("warehouses_completed", warehousesCompleted.get());
    snap.put("load_workers", loadWorkers);
    snap.put("inserts_total", insertsTotal.get());
    snap.put("inserts_per_sec", MetricFormat.round1(insertsPerSec));
    snap.put("now_ms", System.currentTimeMillis());
    return snap;
  }
}
