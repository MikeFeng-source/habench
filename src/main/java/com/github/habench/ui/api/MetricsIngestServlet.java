package com.github.habench.ui.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.github.habench.metric.TimeSeriesStore;
import com.github.habench.ui.JsonUtil;
import com.github.habench.ui.UiMetricsHub;

/**
 * Accepts metric series + driver snapshot from a remote experiment JVM.
 *
 * <pre>
 * POST /api/metrics/ingest
 * {
 *   "timestamp_nanos": 123,
 *   "mode": "SYSBENCH",
 *   "snapshot": { ... },
 *   "statements": [ {"query":"SELECT ...", "count":1, ...}, ... ],
 *   "series": [ {"name":"jdbc.driver.tps","timestamp_nanos":1,"value":10.0}, ... ]
 * }
 * </pre>
 */
public class MetricsIngestServlet extends HttpServlet {
  private static final long serialVersionUID = 1L;

  @Override
  protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    resp.setContentType("application/json;charset=UTF-8");
    try {
      Map<String, Object> body = JsonUtil.fromJson(JsonUtil.readBody(req.getReader()), Map.class);
      if (body == null) {
        writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "empty body");
        return;
      }

      TimeSeriesStore store = UiMetricsHub.getStore();
      if (store == null) {
        writeError(resp, HttpServletResponse.SC_SERVICE_UNAVAILABLE, "metrics store not ready");
        return;
      }

      Object seriesObj = body.get("series");
      int accepted = 0;
      if (seriesObj instanceof List) {
        @SuppressWarnings("unchecked")
        List<Object> series = (List<Object>) seriesObj;
        for (Object item : series) {
          if (!(item instanceof Map)) {
            continue;
          }
          @SuppressWarnings("unchecked")
          Map<String, Object> point = (Map<String, Object>) item;
          String name = String.valueOf(point.get("name"));
          if (name == null || "null".equals(name) || name.isEmpty()) {
            continue;
          }
          long ts = toLong(point.get("timestamp_nanos"), System.currentTimeMillis() * 1_000_000L);
          double value = toDouble(point.get("value"), 0.0);
          store.record(name, ts, value);
          accepted++;
        }
      }

      Object snap = body.get("snapshot");
      if (snap instanceof Map) {
        @SuppressWarnings("unchecked")
        Map<String, Object> snapshot = (Map<String, Object>) snap;
        UiMetricsHub.updateIngestedSnapshot(snapshot);
      }

      Object stmts = body.get("statements");
      if (stmts instanceof List) {
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) stmts;
        // Ignore empty payloads so a late/idle flush cannot wipe retained rows
        // needed by /api/driver/statements for auto reports.
        if (!rows.isEmpty()) {
          UiMetricsHub.updateIngestedStatements(rows);
        }
      }

      Map<String, Object> result = Collections.singletonMap("accepted", Integer.valueOf(accepted));
      resp.setStatus(HttpServletResponse.SC_ACCEPTED);
      resp.getOutputStream().write(JsonUtil.toJson(result).getBytes(StandardCharsets.UTF_8));
    } catch (Exception e) {
      writeError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
    }
  }

  private static long toLong(Object v, long fallback) {
    if (v instanceof Number) {
      return ((Number) v).longValue();
    }
    if (v != null) {
      try {
        return Long.parseLong(String.valueOf(v));
      } catch (NumberFormatException ignored) {
      }
    }
    return fallback;
  }

  private static double toDouble(Object v, double fallback) {
    if (v instanceof Number) {
      return ((Number) v).doubleValue();
    }
    if (v != null) {
      try {
        return Double.parseDouble(String.valueOf(v));
      } catch (NumberFormatException ignored) {
      }
    }
    return fallback;
  }

  private static void writeError(HttpServletResponse resp, int status, String message) throws IOException {
    resp.setStatus(status);
    resp.getOutputStream().write(
        JsonUtil.toJson(Collections.singletonMap("error", message))
            .getBytes(StandardCharsets.UTF_8));
  }
}
