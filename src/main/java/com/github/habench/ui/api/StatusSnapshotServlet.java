package com.github.habench.ui.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.github.habench.bench.util.JdbcEndpointPoolMetrics;
import com.github.habench.metric.BenchmarkMetrics;
import com.github.habench.ui.JsonUtil;
import com.github.habench.ui.UiMetricsHub;

public class StatusSnapshotServlet extends HttpServlet {
  private static final long serialVersionUID = 1L;

  @Override
  protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    resp.setContentType("application/json;charset=UTF-8");
    resp.setCharacterEncoding("UTF-8");
    resp.getOutputStream().write(JsonUtil.toJson(resolveSnapshot()).getBytes(StandardCharsets.UTF_8));
  }

  /**
   * Prefer local driver metrics when this JVM is actively running a workload;
   * otherwise serve the latest ingested snapshot from a remote experiment JVM.
   * Stale remote snaps (no ingest within {@link UiMetricsHub#REMOTE_INGEST_FRESH_MS})
   * fall back to local idle so "运行中" does not stick after the experiment exits.
   */
  static Map<String, Object> resolveSnapshot() {
    Map<String, Object> local = BenchmarkMetrics.snapshot();
    Map<String, Object> remote = UiMetricsHub.getIngestedSnapshot();
    Map<String, Object> chosen;
    if (remote == null || remote.isEmpty() || !UiMetricsHub.isIngestedSnapshotFresh()) {
      chosen = local;
    } else if (isIdle(local)) {
      chosen = remote;
    } else {
      Object localNow = local.get("now_ms");
      long localMs = localNow instanceof Number ? ((Number) localNow).longValue() : 0L;
      long remoteMs = UiMetricsHub.getIngestedSnapshotAtMs();
      Object remoteNow = remote.get("now_ms");
      if (remoteNow instanceof Number) {
        remoteMs = Math.max(remoteMs, ((Number) remoteNow).longValue());
      }
      chosen = remoteMs > localMs + 1500L ? remote : local;
    }
    return withJdbcDriver(chosen);
  }

  /** Fill jdbc_driver label from URL when remote ingest omitted it. */
  private static Map<String, Object> withJdbcDriver(Map<String, Object> snap) {
    if (snap == null || snap.isEmpty()) {
      return snap;
    }
    LinkedHashMap<String, Object> copy = new LinkedHashMap<String, Object>(snap);
    Object existing = copy.get("jdbc_driver");
    if (existing == null || String.valueOf(existing).trim().isEmpty()) {
      JdbcEndpointPoolMetrics.enrichJdbcDriverLabel(copy);
    }
    JdbcEndpointPoolMetrics.enrichDbProductFromUrl(copy);
    return copy;
  }

  private static boolean isIdle(Map<String, Object> snap) {
    if (snap == null || snap.isEmpty()) {
      return true;
    }
    Object mode = snap.get("mode");
    if (mode != null && "IDLE".equalsIgnoreCase(String.valueOf(mode))) {
      return true;
    }
    Object phase = snap.get("phase");
    String p = phase != null ? String.valueOf(phase) : "";
    if ("STOPPED".equalsIgnoreCase(p) || "DONE".equalsIgnoreCase(p)
        || "FAILED".equalsIgnoreCase(p)) {
      return true;
    }
    return "INIT".equalsIgnoreCase(p)
        && BenchmarkMetrics.getMode() == BenchmarkMetrics.Mode.NONE;
  }
}
