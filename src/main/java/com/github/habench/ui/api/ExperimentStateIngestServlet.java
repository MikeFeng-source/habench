package com.github.habench.ui.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.github.habench.ui.ExperimentStateHolder;
import com.github.habench.ui.JsonUtil;
import com.github.habench.ui.UiMetricsHub;

/**
 * Accepts experiment timeline / phase state from a remote experiment JVM.
 *
 * <pre>POST /api/experiments/ingest  { experiment_id, phase, timeline, ... }</pre>
 */
public class ExperimentStateIngestServlet extends HttpServlet {
  private static final long serialVersionUID = 1L;

  @Override
  protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    resp.setContentType("application/json;charset=UTF-8");
    try {
      Map<String, Object> body = JsonUtil.fromJson(JsonUtil.readBody(req.getReader()), Map.class);
      if (body == null || body.isEmpty()) {
        writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "empty body");
        return;
      }
      if (!body.containsKey("experiment_id") && !body.containsKey("phase")) {
        writeError(resp, HttpServletResponse.SC_BAD_REQUEST,
            "body must contain experiment_id or phase");
        return;
      }
      Object phaseObj = body.get("phase");
      Map<String, Object> prev = ExperimentStateHolder.snapshot();
      String prevId = prev == null ? ""
          : String.valueOf(prev.get("experiment_id") == null ? "" : prev.get("experiment_id"));
      String newId = String.valueOf(body.get("experiment_id") == null ? "" : body.get("experiment_id"));

      if (phaseObj != null) {
        String phase = String.valueOf(phaseObj).trim().toUpperCase();
        // New experiment: wipe UI chart history so consecutive batch runs do not
        // bleed previous DB peaks into the next report/query window.
        boolean newExperiment = !newId.isEmpty() && !newId.equals(prevId);
        if (newExperiment && ("CREATED".equals(phase) || "PREPARING".equals(phase))) {
          UiMetricsHub.clearTimeSeries();
          UiMetricsHub.clearIngestedSnapshot();
        } else if ("CREATED".equals(phase)) {
          UiMetricsHub.clearTimeSeries();
        }
      }

      ExperimentStateHolder.update(body);

      if (phaseObj != null) {
        String phase = String.valueOf(phaseObj).trim().toUpperCase();
        // Terminal / cleared experiment must not leave a sticky RUNNING driver snap.
        if ("IDLE".equals(phase) || "COMPLETED".equals(phase) || "FAILED".equals(phase)) {
          UiMetricsHub.markIngestedSnapshotIdle();
        }
      }
      resp.setStatus(HttpServletResponse.SC_ACCEPTED);
      resp.getOutputStream().write(JsonUtil.toJson(
          Collections.singletonMap("accepted", Boolean.TRUE))
          .getBytes(StandardCharsets.UTF_8));
    } catch (Exception e) {
      writeError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
    }
  }

  private static void writeError(HttpServletResponse resp, int status, String message) throws IOException {
    resp.setStatus(status);
    resp.getOutputStream().write(
        JsonUtil.toJson(Collections.singletonMap("error", message))
            .getBytes(StandardCharsets.UTF_8));
  }
}
