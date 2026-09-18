package com.github.habench.ui;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Latest HA experiment state for the monitoring UI (updated by {@code ExperimentOrchestrator}).
 */
public final class ExperimentStateHolder {
  private static volatile Map<String, Object> current = Collections.emptyMap();
  private static volatile long updatedAtMs;

  private ExperimentStateHolder() {}

  public static void update(Map<String, Object> state) {
    current = state != null ? state : Collections.<String, Object>emptyMap();
    updatedAtMs = state != null && !state.isEmpty() ? System.currentTimeMillis() : 0L;
  }

  public static Map<String, Object> snapshot() {
    return current;
  }

  public static long getUpdatedAtMs() {
    return updatedAtMs;
  }

  /**
   * When the experiment JVM stops ingesting metrics mid-run, rewrite a sticky non-terminal
   * phase to {@code INTERRUPTED} so the UI does not keep showing「实验中」.
   */
  public static Map<String, Object> snapshotForApi() {
    Map<String, Object> snap = current;
    if (snap == null || snap.isEmpty()) {
      return Collections.emptyMap();
    }
    Object phaseObj = snap.get("phase");
    String phase = phaseObj != null ? String.valueOf(phaseObj).trim().toUpperCase() : "";
    if (isTerminalOrIdle(phase)) {
      return snap;
    }
    // Live runs publish metrics ~2s; reuse the same freshness window as driver snaps.
    if (UiMetricsHub.isIngestedSnapshotFresh()) {
      return snap;
    }
    LinkedHashMap<String, Object> copy = new LinkedHashMap<String, Object>(snap);
    copy.put("phase", "INTERRUPTED");
    copy.put("interrupted", Boolean.TRUE);
    if (copy.get("failure_reason") == null) {
      copy.put("failure_reason", "experiment ingest stopped (process interrupted or exited)");
    }
    return copy;
  }

  private static boolean isTerminalOrIdle(String phase) {
    return phase.isEmpty()
        || "COMPLETED".equals(phase)
        || "FAILED".equals(phase)
        || "IDLE".equals(phase)
        || "INTERRUPTED".equals(phase);
  }
}
