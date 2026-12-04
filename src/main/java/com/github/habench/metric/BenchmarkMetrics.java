package com.github.habench.metric;

import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Dispatches metrics flush/snapshot by driver mode (LOAD vs TPCC).
 */
public final class BenchmarkMetrics {
  public enum Mode {
    NONE, LOAD, TPCC, SYSBENCH, TSBS, JMETER
  }

  private static volatile Mode mode = Mode.NONE;

  /**
   * When false, idle mode does not write zero driver gauges. Standalone UI sets this
   * false while a remote experiment is actively ingesting, otherwise zero pads dilute
   * averaged chart buckets (e.g. live TPS card ~192 vs chart ~160).
   */
  private static volatile BooleanSupplier idleDriverPadAllowed = () -> true;

  private BenchmarkMetrics() {}

  public static void setMode(Mode newMode) {
    mode = newMode;
  }

  public static Mode getMode() {
    return mode;
  }

  /** Optional gate for idle zero-pad; null restores default (always allow). */
  public static void setIdleDriverPadAllowed(BooleanSupplier allowed) {
    idleDriverPadAllowed = allowed != null ? allowed : () -> true;
  }

  public static void flushToStore(TimeSeriesStore store, long timestampNanos) {
    JdbcStatementMetrics.flushToStore(store, timestampNanos);
    com.github.habench.bench.util.JdbcEndpointPoolMetrics.flushToStore(store, timestampNanos);
    switch (mode) {
      case LOAD:
        LoadMetrics.flushToStore(store, timestampNanos);
        break;
      case TPCC:
        TpccMetrics.flushToStore(store, timestampNanos);
        break;
      case SYSBENCH:
        com.github.habench.bench.util.JdbcDriverMetrics.flushToStore(store,
            timestampNanos);
        break;
      case TSBS:
        TsbsMetrics.flushToStore(store, timestampNanos);
        break;
      case JMETER:
        JmeterMetrics.flushToStore(store, timestampNanos);
        break;
      default:
        // Keep time axis moving after load stops: write zero data points
        // for all driver types so front-end charts continue to show
        // a live time axis even when no benchmark is running.
        // Skip while a remote experiment owns the series (see setIdleDriverPadAllowed).
        if (!idleDriverPadAllowed.getAsBoolean()) {
          break;
        }
        store.record("bmsql.driver.tps", timestampNanos, 0.0);
        store.record("bmsql.driver.nopm", timestampNanos, 0.0);
        store.record("bmsql.driver.nopm.per.warehouse", timestampNanos, 0.0);
        store.record("bmsql.driver.nopm.limit", timestampNanos,
            TpccMetrics.NOPM_LIMIT_PER_WAREHOUSE);
        store.record("bmsql.driver.sut.queue.depth", timestampNanos, 0.0);
        store.record("bmsql.driver.tx.errors", timestampNanos, 0.0);
        store.record("jdbc.driver.tps", timestampNanos, 0.0);
        store.record("bmsql.tsbs.rows.per_sec", timestampNanos, 0.0);
        break;
    }
  }

  public static Map<String, Object> snapshot() {
    Map<String, Object> snap;
    switch (mode) {
      case LOAD:
        snap = LoadMetrics.snapshot();
        break;
      case TPCC:
        snap = TpccMetrics.snapshot();
        break;
      case SYSBENCH:
        snap = com.github.habench.bench.util.JdbcDriverMetrics.snapshot();
        break;
      case TSBS:
        snap = TsbsMetrics.snapshot();
        break;
      case JMETER:
        snap = JmeterMetrics.snapshot();
        break;
      default:
        snap = driverSnapshotIfPresent();
        break;
    }
    com.github.habench.bench.util.JdbcEndpointPoolMetrics.enrichSnapshot(snap);
    return snap;
  }

  /** Keep last sysbench driver totals visible after stop (phase STOPPED), but as IDLE mode. */
  private static Map<String, Object> driverSnapshotIfPresent() {
    if (com.github.habench.bench.util.JdbcDriverMetrics.getDriverId()
        .equalsIgnoreCase("sysbench")) {
      Map<String, Object> driverSnap =
          com.github.habench.bench.util.JdbcDriverMetrics.snapshot();
      String phase = String.valueOf(driverSnap.get("phase"));
      if ("STOPPED".equalsIgnoreCase(phase) || "DONE".equalsIgnoreCase(phase)
          || "FAILED".equalsIgnoreCase(phase)) {
        Map<String, Object> idle = idleSnapshot();
        // Preserve cumulative counters for the summary rail after stop.
        if (driverSnap.get("total_transactions") != null) {
          idle.put("total_transactions", driverSnap.get("total_transactions"));
        }
        if (driverSnap.get("total_errors") != null) {
          idle.put("total_errors", driverSnap.get("total_errors"));
        }
        return idle;
      }
      if (!"INIT".equals(phase)) {
        return driverSnap;
      }
    }
    if ("DONE".equals(TsbsMetrics.getPhase())
        || "STOPPED".equals(TsbsMetrics.getPhase())
        || "LOADING".equals(TsbsMetrics.getPhase())
        || "QUERYING".equals(TsbsMetrics.getPhase())
        || "FAILED".equals(TsbsMetrics.getPhase())) {
      return TsbsMetrics.snapshot();
    }
    String jmPhase = JmeterMetrics.getPhase();
    if ("RUNNING".equals(jmPhase) || "STOPPED".equals(jmPhase) || "FAILED".equals(jmPhase)
        || "READY".equals(jmPhase) || "PREPARING".equals(jmPhase)) {
      return JmeterMetrics.snapshot();
    }
    return idleSnapshot();
  }

  private static Map<String, Object> idleSnapshot() {
    java.util.LinkedHashMap<String, Object> snap = new java.util.LinkedHashMap<String, Object>();
    snap.put("mode", "IDLE");
    snap.put("phase", "INIT");
    snap.put("warehouses", 0);
    snap.put("sut_threads", 0);
    snap.put("tps", 0.0);
    snap.put("nopm", 0.0);
    snap.put("nopm_per_warehouse", 0.0);
    snap.put("nopm_limit", TpccMetrics.NOPM_LIMIT_PER_WAREHOUSE);
    snap.put("sut_queue_depth", 0);
    snap.put("total_transactions", 0);
    snap.put("total_errors", 0);
    snap.put("now_ms", System.currentTimeMillis());
    return snap;
  }
}

