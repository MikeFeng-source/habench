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

package com.github.habench.metric;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** TSBS load/query subprocess metrics for the UI. */
public final class TsbsMetrics {
  private static volatile String phase = "INIT";
  private static volatile int workers = 0;
  private static final AtomicLong rowsTotal = new AtomicLong();
  private static final AtomicLong metricsTotal = new AtomicLong();
  private static final AtomicLong queriesOk = new AtomicLong();
  private static final AtomicLong queriesFail = new AtomicLong();
  private static volatile double rowsPerSec = 0;
  private static volatile double metricsPerSec = 0;
  private static volatile double queriesPerSec = 0;
  private static volatile long lastFlushRows = 0;
  private static volatile long lastFlushMs = 0;
  private static volatile String lastMessage = "";

  private TsbsMetrics() {}

  public static void reset(int workerCount) {
    workers = workerCount;
    rowsTotal.set(0);
    metricsTotal.set(0);
    queriesOk.set(0);
    queriesFail.set(0);
    rowsPerSec = 0;
    metricsPerSec = 0;
    queriesPerSec = 0;
    lastFlushRows = 0;
    lastFlushMs = System.currentTimeMillis();
    lastMessage = "";
    phase = "READY";
  }

  public static void setPhase(String newPhase) {
    phase = newPhase;
  }

  public static String getPhase() {
    return phase;
  }

  public static void setMessage(String message) {
    lastMessage = message != null ? message : "";
  }

  public static void recordRows(long rows, double rate) {
    rowsTotal.set(rows);
    rowsPerSec = MetricFormat.round1(rate);
  }

  public static void recordMetrics(long metrics, double rate) {
    metricsTotal.set(metrics);
    metricsPerSec = MetricFormat.round1(rate);
  }

  public static void recordRates(double metricRate, double rowRate) {
    metricsPerSec = MetricFormat.round1(metricRate);
    rowsPerSec = MetricFormat.round1(rowRate);
  }

  public static void recordQueries(long ok, long fail, double qps) {
    queriesOk.set(ok);
    queriesFail.set(fail);
    queriesPerSec = MetricFormat.round1(qps);
  }

  public static void flushToStore(TimeSeriesStore store, long timestampNanos) {
    long rows = rowsTotal.get();
    long nowMs = System.currentTimeMillis();
    if (lastFlushRows > 0 && rowsPerSec <= 0 && lastFlushMs > 0) {
      double elapsedSec = Math.max(0.001, (nowMs - lastFlushMs) / 1000.0);
      rowsPerSec = MetricFormat.round1((rows - lastFlushRows) / elapsedSec);
    }
    lastFlushRows = rows;
    lastFlushMs = nowMs;
    store.record("bmsql.tsbs.rows.total", timestampNanos, rows);
    store.record("bmsql.tsbs.rows.per_sec", timestampNanos, MetricFormat.round1(rowsPerSec));
    // RecoveryDetector / Console TPS charts read jdbc.driver.tps for sysbench-style queries.
    store.record("jdbc.driver.tps", timestampNanos, MetricFormat.round1(rowsPerSec));
    store.record("bmsql.tsbs.metrics.total", timestampNanos, metricsTotal.get());
    store.record("bmsql.tsbs.metrics.per_sec", timestampNanos, MetricFormat.round1(metricsPerSec));
    store.record("bmsql.tsbs.workers", timestampNanos, workers);
    store.record("bmsql.tsbs.queries.ok", timestampNanos, queriesOk.get());
    store.record("bmsql.tsbs.queries.fail", timestampNanos, queriesFail.get());
    store.record("bmsql.tsbs.queries.per_sec", timestampNanos, MetricFormat.round1(queriesPerSec));
  }

  public static Map<String, Object> snapshot() {
    LinkedHashMap<String, Object> snap = new LinkedHashMap<String, Object>();
    snap.put("mode", "TSBS");
    snap.put("phase", phase);
    snap.put("sut_threads", workers);
    snap.put("inserts_total", rowsTotal.get());
    snap.put("inserts_per_sec", MetricFormat.round1(rowsPerSec));
    snap.put("tsbs_metrics_total", metricsTotal.get());
    snap.put("tsbs_metrics_per_sec", MetricFormat.round1(metricsPerSec));
    snap.put("tsbs_queries_ok", queriesOk.get());
    snap.put("tsbs_queries_fail", queriesFail.get());
    snap.put("tsbs_queries_per_sec", MetricFormat.round1(queriesPerSec));
    snap.put("tsbs_message", lastMessage);
    snap.put("tps", MetricFormat.round1(rowsPerSec));
    snap.put("total_transactions", rowsTotal.get() + queriesOk.get());
    snap.put("total_errors", queriesFail.get());
    snap.put("warehouses", 0);
    snap.put("now_ms", System.currentTimeMillis());
    snap.put("test_kind",
        com.github.habench.bench.tsbs.TsbsRuntime.isRatePacingEnabled()
            ? "steady" : "stress");
    return snap;
  }
}
