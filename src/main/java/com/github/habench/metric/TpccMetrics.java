package com.github.habench.metric;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import com.github.habench.bench.tpcc.jTPCC;
import com.github.habench.bench.tpcc.jTPCCTData;

/**
 * TPC-C driver metrics (metric.Registry style, self-contained).
 */
public final class TpccMetrics {
  public static final double NOPM_LIMIT_PER_WAREHOUSE = 12.86;

  private static volatile String phase = "INIT";
  private static volatile double tps = 0;
  private static volatile double nopm = 0;
  private static volatile int sutQueueDepth = 0;
  private static volatile long totalErrors = 0;
  private static volatile long totalTransactions = 0;
  private static volatile long totalSuccessTransactions = 0;
  private static volatile long totalSuccessNewOrders = 0;

  private static final AtomicLong[] txCountByType = new AtomicLong[jTPCCTData.TT_DELIVERY_BG + 1];
  private static final AtomicLong[] txErrorByType = new AtomicLong[jTPCCTData.TT_DELIVERY_BG + 1];
  // EWMA latency estimate (exponential weighted moving average, was incorrectly named "p90")
  private static final double[] ewmaLatencyMs = new double[jTPCCTData.TT_DELIVERY_BG + 1];

  static {
    for (int i = 0; i <= jTPCCTData.TT_DELIVERY_BG; i++) {
      txCountByType[i] = new AtomicLong();
      txErrorByType[i] = new AtomicLong();
    }
  }

  private static volatile long lastFlushTxCount = 0;
  private static volatile long lastFlushSuccessTxCount = 0;
  private static volatile long lastFlushSuccessNewOrderCount = 0;
  private static volatile long lastFlushNanos = 0;
  private static volatile double completedTps = 0;
  private static volatile double completedNopm = 0;

  /** Success-only counters since last scheduler SCHED_REPORT (reset after publish). */
  private static volatile long reportIntervalSuccessTx = 0;
  private static volatile long reportIntervalSuccessNewOrder = 0;

  private TpccMetrics() {}

  public static void setPhase(String newPhase) {
    phase = newPhase;
  }

  public static void updateSchedulerReport(double tpsValue, double nopmValue) {
    tps = MetricFormat.round1(tpsValue);
    nopm = MetricFormat.round1(nopmValue);
  }

  /** Backward-compatible overload for callers that still pass whole-number rates. */
  public static void updateSchedulerReport(long tpsValue, long nopmValue) {
    updateSchedulerReport((double) tpsValue, (double) nopmValue);
  }

  /**
   * Publish success-only TPS/tpmC for scheduler log lines (not dispatch counts).
   * Returns [tps, tpmC] for logging.
   */
  public static double[] publishReportIntervalRates(int intervalSec) {
    int sec = Math.max(1, intervalSec);
    long tx = reportIntervalSuccessTx;
    long no = reportIntervalSuccessNewOrder;
    reportIntervalSuccessTx = 0;
    reportIntervalSuccessNewOrder = 0;
    double rtps = (double) tx / (double) sec;
    double rn = (double) no * 60.0 / (double) sec;
    updateSchedulerReport(rtps, rn);
    return new double[] { MetricFormat.round1(rtps), MetricFormat.round1(rn) };
  }

  public static void setSutQueueDepth(int depth) {
    sutQueueDepth = depth;
  }

  public static void recordTransaction(int transType, long latencyMs, boolean error, boolean rbk) {
    if (transType < 0 || transType > jTPCCTData.TT_DELIVERY_BG) {
      return;
    }
    totalTransactions++;
    txCountByType[transType].incrementAndGet();
    if (!error) {
      totalSuccessTransactions++;
      reportIntervalSuccessTx++;
      if (transType == jTPCCTData.TT_NEW_ORDER && !rbk) {
        totalSuccessNewOrders++;
        reportIntervalSuccessNewOrder++;
      }
    } else {
      totalErrors++;
      txErrorByType[transType].incrementAndGet();
    }
    if (!error && !rbk) {
      updateEwmaLatency(transType, latencyMs);
    }
  }

  /**
   * Exponential weighted moving average (EWMA) — smooths latency over time.
   * Not a percentile; provides a trend estimate weighted 90% historical / 10% current.
   */
  private static void updateEwmaLatency(int transType, long latencyMs) {
    double current = ewmaLatencyMs[transType];
    if (current == 0) {
      ewmaLatencyMs[transType] = latencyMs;
    } else {
      ewmaLatencyMs[transType] = current * 0.9 + latencyMs * 0.1;
    }
  }

  public static void flushToStore(TimeSeriesStore store, long timestampNanos) {
    // Success-only completed-tx rate between metric flushes (UiIngest ~2s).
    long successTxNow = totalSuccessTransactions;
    long successNoNow = totalSuccessNewOrders;
    if (lastFlushNanos > 0 && timestampNanos > lastFlushNanos) {
      double secs = (timestampNanos - lastFlushNanos) / 1_000_000_000.0;
      if (secs > 0) {
        completedTps = MetricFormat.round1((successTxNow - lastFlushSuccessTxCount) / secs);
        completedNopm = MetricFormat.round1(
            (successNoNow - lastFlushSuccessNewOrderCount) / secs * 60.0);
      }
    }
    lastFlushTxCount = totalTransactions;
    lastFlushSuccessTxCount = successTxNow;
    lastFlushSuccessNewOrderCount = successNoNow;
    lastFlushNanos = timestampNanos;

    // Prefer success-only completed rates; fall back to scheduler dispatch counters.
    double chartTps = completedTps > 0 ? completedTps : tps;
    double chartNopm = completedNopm > 0 ? completedNopm : nopm;
    double tpsRounded = MetricFormat.round1(chartTps);
    store.record("bmsql.driver.tps", timestampNanos, tpsRounded);
    store.record("bmsql.driver.tps.success", timestampNanos, MetricFormat.round1(completedTps));
    // Alias for consoles that default to jdbc.driver.tps (sysbench-style chart queries).
    store.record("jdbc.driver.tps", timestampNanos, tpsRounded);
    store.record("bmsql.driver.tpm", timestampNanos, MetricFormat.round1(chartTps * 60.0));
    store.record("bmsql.driver.nopm", timestampNanos, MetricFormat.round1(chartNopm));
    store.record("bmsql.driver.nopm.success", timestampNanos, MetricFormat.round1(chartNopm));
    double perWh = jTPCC.useWarehouses > 0 ? nopm / jTPCC.useWarehouses : 0;
    store.record("bmsql.driver.nopm.per.warehouse", timestampNanos, MetricFormat.round1(perWh));
    store.record("bmsql.driver.nopm.limit", timestampNanos, NOPM_LIMIT_PER_WAREHOUSE);
    store.record("bmsql.driver.sut.queue.depth", timestampNanos, sutQueueDepth);
    store.record("bmsql.driver.tx.errors", timestampNanos, totalErrors);
    for (int tt = jTPCCTData.TT_NEW_ORDER; tt <= jTPCCTData.TT_DELIVERY_BG; tt++) {
      String type = jTPCCTData.trans_type_names[tt];
      store.record("bmsql.driver.tx.count." + type, timestampNanos, txCountByType[tt].get());
      // EWMA latency stored as "latency.ewma" (was incorrectly named "p90")
      store.record("bmsql.driver.tx.latency.ewma." + type, timestampNanos,
          MetricFormat.round1(ewmaLatencyMs[tt] / 1000.0));
    }
  }

  public static Map<String, Object> snapshot() {
    LinkedHashMap<String, Object> snap = new LinkedHashMap<String, Object>();
    snap.put("mode", "TPCC");
    snap.put("run_id", jTPCC.runID);
    snap.put("phase", phase);
    snap.put("warehouses", jTPCC.useWarehouses);
    snap.put("sut_threads", jTPCC.numSUTThreads);
    double snapTps = completedTps > 0 ? completedTps : tps;
    double snapNopm = completedNopm > 0 ? completedNopm : nopm;
    snap.put("tps", MetricFormat.round1(snapTps));
    snap.put("nopm", MetricFormat.round1(snapNopm));
    snap.put("tps_dispatch", MetricFormat.round1(tps));
    snap.put("nopm_dispatch", MetricFormat.round1(nopm));
    snap.put("total_success_transactions", totalSuccessTransactions);
    snap.put("total_success_new_orders", totalSuccessNewOrders);
    double perWh = jTPCC.useWarehouses > 0 ? nopm / jTPCC.useWarehouses : 0;
    snap.put("nopm_per_warehouse", MetricFormat.round1(perWh));
    snap.put("nopm_limit", NOPM_LIMIT_PER_WAREHOUSE);
    snap.put("sut_queue_depth", sutQueueDepth);
    snap.put("total_transactions", totalTransactions);
    snap.put("total_errors", totalErrors);
    snap.put("completed_success_tps", MetricFormat.round1(completedTps));
    snap.put("completed_success_nopm", MetricFormat.round1(completedNopm));
    snap.put("csv_begin_ms", jTPCC.csv_begin);
    snap.put("result_begin_ms", jTPCC.result_begin);
    snap.put("result_end_ms", jTPCC.result_end);
    snap.put("now_ms", System.currentTimeMillis());

    LinkedHashMap<String, Double> ewmaLatency = new LinkedHashMap<String, Double>();
    LinkedHashMap<String, Long> counts = new LinkedHashMap<String, Long>();
    for (int tt = jTPCCTData.TT_NEW_ORDER; tt <= jTPCCTData.TT_DELIVERY_BG; tt++) {
      String type = jTPCCTData.trans_type_names[tt];
      ewmaLatency.put(type, MetricFormat.round1(ewmaLatencyMs[tt] / 1000.0));
      counts.put(type, txCountByType[tt].get());
    }
    snap.put("ewma_latency_sec", ewmaLatency);
    snap.put("tx_count_by_type", counts);
    snap.put("test_kind",
        com.github.habench.bench.tpcc.TpccRuntime.isRateLimited() ? "steady" : "stress");
    return snap;
  }
}
