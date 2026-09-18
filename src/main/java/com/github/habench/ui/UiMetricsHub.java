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

package com.github.habench.ui;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.github.habench.metric.TimeSeriesStore;

/**
 * Holds the UI process TimeSeriesStore and last ingested driver snapshot
 * so remote experiment JVMs can push metrics into the monitoring UI.
 */
public final class UiMetricsHub {
  /** Remote ingest older than this is treated as stale (experiment JVM gone). */
  public static final long REMOTE_INGEST_FRESH_MS = 15_000L;

  private static volatile TimeSeriesStore store;
  private static volatile Map<String, Object> ingestedSnapshot = Collections.emptyMap();
  private static volatile long ingestedSnapshotAtMs;
  private static volatile List<Map<String, Object>> ingestedStatements = Collections.emptyList();

  private UiMetricsHub() {}

  public static void registerStore(TimeSeriesStore timeSeriesStore) {
    store = timeSeriesStore;
  }

  public static TimeSeriesStore getStore() {
    return store;
  }

  public static void updateIngestedSnapshot(Map<String, Object> snapshot) {
    if (snapshot == null) {
      return;
    }
    ingestedSnapshot = snapshot;
    ingestedSnapshotAtMs = System.currentTimeMillis();
  }

  /** JDBC statement rows from the experiment JVM (see {@code /api/driver/statements}). */
  public static void updateIngestedStatements(List<Map<String, Object>> rows) {
    if (rows == null) {
      return;
    }
    ingestedStatements = rows;
    // Keep freshness aligned with snapshot when statements arrive in the same ingest.
    if (ingestedSnapshotAtMs <= 0L) {
      ingestedSnapshotAtMs = System.currentTimeMillis();
    }
  }

  /** Drop chart history (new experiment start in a batch run). */
  public static void clearTimeSeries() {
    TimeSeriesStore s = store;
    if (s != null) {
      s.clear();
    }
  }

  /**
   * Clears sticky remote driver state after the experiment JVM stops ingesting,
   * so the Console does not keep showing {@code RUNNING}.
   */
  public static void clearIngestedSnapshot() {
    ingestedSnapshot = Collections.emptyMap();
    ingestedSnapshotAtMs = 0L;
    ingestedStatements = Collections.emptyList();
  }

  /** Marks the last remote snap as idle without wiping chart history or statement rows. */
  public static void markIngestedSnapshotIdle() {
    Map<String, Object> prev = ingestedSnapshot;
    LinkedHashMap<String, Object> idle = new LinkedHashMap<String, Object>();
    if (prev != null && !prev.isEmpty()) {
      idle.putAll(prev);
    }
    idle.put("mode", "IDLE");
    idle.put("phase", "INIT");
    idle.put("tps", 0.0);
    idle.put("sut_threads", 0);
    idle.put("now_ms", System.currentTimeMillis());
    ingestedSnapshot = idle;
    ingestedSnapshotAtMs = 0L;
    // Keep last statement rows so post-run reports can still read /api/driver/statements.
  }

  public static Map<String, Object> getIngestedSnapshot() {
    return ingestedSnapshot;
  }

  public static List<Map<String, Object>> getIngestedStatements() {
    return ingestedStatements;
  }

  public static long getIngestedSnapshotAtMs() {
    return ingestedSnapshotAtMs;
  }

  public static boolean isIngestedSnapshotFresh() {
    long at = ingestedSnapshotAtMs;
    return at > 0L && System.currentTimeMillis() - at <= REMOTE_INGEST_FRESH_MS;
  }
}
