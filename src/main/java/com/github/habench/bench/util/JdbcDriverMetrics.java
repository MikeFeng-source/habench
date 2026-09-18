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

package com.github.habench.bench.util;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import com.github.habench.metric.TimeSeriesStore;

/**
 * JDBC driver metrics (sysbench-like workloads) for HA orchestration and UI.
 */
import com.github.habench.metric.MetricFormat;

public final class JdbcDriverMetrics {
  private static volatile String driverId = "none";
  private static volatile String phase = "INIT";
  private static volatile double tps = 0;
  private static volatile int workerThreads = 0;
  private static volatile long totalErrors = 0;
  private static volatile long totalTransactions = 0;
  private static volatile int schemaTablesTotal = 0;
  private static volatile int schemaTablesCompleted = 0;

  private static final ConcurrentHashMap<String, AtomicLong> txCountByType =
      new ConcurrentHashMap<String, AtomicLong>();
  // EWMA latency estimate (exponential weighted moving average, was incorrectly named "p90")
  private static final ConcurrentHashMap<String, Double> ewmaLatencyMs =
      new ConcurrentHashMap<String, Double>();

  private JdbcDriverMetrics() {}

  public static void reset(String driver) {
    driverId = driver != null ? driver : "none";
    phase = "INIT";
    tps = 0;
    workerThreads = 0;
    totalErrors = 0;
    totalTransactions = 0;
    schemaTablesTotal = 0;
    schemaTablesCompleted = 0;
    txCountByType.clear();
    ewmaLatencyMs.clear();
  }

  public static void setSchemaProgress(int completed, int total) {
    schemaTablesCompleted = Math.max(0, completed);
    schemaTablesTotal = Math.max(0, total);
  }

  public static void clearSchemaProgress() {
    schemaTablesTotal = 0;
    schemaTablesCompleted = 0;
  }

  public static void setPhase(String newPhase) {
    phase = newPhase;
  }

  public static void setWorkerThreads(int threads) {
    workerThreads = threads;
  }

  public static void updateTps(double value) {
    tps = MetricFormat.round1(value);
  }

  public static void recordTransaction(String type, long latencyMs, boolean error) {
    totalTransactions++;
    counter(type).incrementAndGet();
    if (error) {
      totalErrors++;
    } else {
      updateEwmaLatency(type, latencyMs);
    }
  }

  /**
   * Exponential weighted moving average (EWMA) — smooths latency over time.
   * Not a percentile; provides a trend estimate weighted 90% historical / 10% current.
   */
  private static void updateEwmaLatency(String type, long latencyMs) {
    Double current = ewmaLatencyMs.get(type);
    if (current == null || current == 0) {
      ewmaLatencyMs.put(type, (double) latencyMs);
    } else {
      ewmaLatencyMs.put(type, current * 0.9 + latencyMs * 0.1);
    }
  }

  public static void flushToStore(TimeSeriesStore store, long timestampNanos) {
    store.record("jdbc.driver.tps", timestampNanos, MetricFormat.round1(tps));
    store.record("jdbc.driver.tpm", timestampNanos, MetricFormat.round1(tps * 60.0));
    store.record("jdbc.driver.tx.errors", timestampNanos, totalErrors);
    for (Map.Entry<String, AtomicLong> entry : txCountByType.entrySet()) {
      store.record("jdbc.driver.tx.count." + entry.getKey(), timestampNanos,
          entry.getValue().get());
      Double lat = ewmaLatencyMs.get(entry.getKey());
      if (lat != null) {
        // EWMA latency stored as "latency.ewma" (was incorrectly named "p90")
        store.record("jdbc.driver.tx.latency.ewma." + entry.getKey(), timestampNanos,
            MetricFormat.round1(lat / 1000.0));
      }
    }
  }

  private static AtomicLong counter(String type) {
    AtomicLong value = txCountByType.get(type);
    if (value != null) {
      return value;
    }
    AtomicLong created = new AtomicLong();
    AtomicLong existing = txCountByType.putIfAbsent(type, created);
    return existing != null ? existing : created;
  }

  public static Map<String, Object> snapshot() {
    LinkedHashMap<String, Object> snap = new LinkedHashMap<String, Object>();
    snap.put("mode", driverId.toUpperCase());
    snap.put("phase", phase);
    snap.put("tps", MetricFormat.round1(tps));
    snap.put("sut_threads", workerThreads);
    snap.put("total_transactions", totalTransactions);
    snap.put("total_errors", totalErrors);
    snap.put("schema_tables_completed", schemaTablesCompleted);
    snap.put("schema_tables_total", schemaTablesTotal);
    snap.put("now_ms", System.currentTimeMillis());

    LinkedHashMap<String, Double> ewmaLatency = new LinkedHashMap<String, Double>();
    LinkedHashMap<String, Long> counts = new LinkedHashMap<String, Long>();
    for (Map.Entry<String, AtomicLong> entry : txCountByType.entrySet()) {
      String type = entry.getKey();
      counts.put(type, entry.getValue().get());
      Double lat = ewmaLatencyMs.get(type);
      ewmaLatency.put(type, MetricFormat.round1(lat != null ? lat / 1000.0 : 0.0));
    }
    snap.put("ewma_latency_sec", ewmaLatency);
    snap.put("tx_count_by_type", counts);
    snap.put("test_kind",
        com.github.habench.bench.sysbench.SysbenchRuntime.isRatePacingEnabled()
            ? "steady" : "stress");
    return snap;
  }

  public static String getDriverId() {
    return driverId;
  }
}
