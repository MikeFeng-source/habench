package com.github.habench.ui.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.github.habench.ui.ExperimentStateHolder;
import com.github.habench.ui.JsonUtil;
import com.github.habench.ui.UIServerHolder;
import com.github.habench.ui.UiServerConfig;
import com.github.habench.ui.UiServerConfigHolder;
import com.github.habench.control.ExperimentService;
import com.github.habench.control.config.ExperimentPathResolver;
import com.github.habench.util.BuildInfo;

public class ExperimentStatusServlet extends HttpServlet {
  private static final long serialVersionUID = 1L;

  @Override
  protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    resp.setContentType("application/json;charset=UTF-8");
    resp.setCharacterEncoding("UTF-8");

    Map<String, Object> body = new LinkedHashMap<String, Object>();
    body.putAll(ExperimentService.getInstance().status());
    body.put("standalone_ui", UIServerHolder.isStandaloneActive());
    body.put("build", BuildInfo.snapshot());
    body.put("experiment_root", ExperimentPathResolver.resolveRoot().toString());
    body.put("realtime_metrics_hint",
        "Start UI first; runExperiment.sh runs a standalone JVM and ingests metrics into this UI.");
    body.put("ingest_endpoints", java.util.Arrays.asList(
        "/api/metrics/ingest", "/api/experiments/ingest"));

    UiServerConfig cfg = UiServerConfigHolder.get();
    if (cfg != null) {
      body.put("auth", cfg.publicAuthInfo());
    }

    Map<String, Object> current = ExperimentStateHolder.snapshotForApi();
    if (current != null && current.containsKey("experiment_id")) {
      body.put("current", current);
    }

    resp.getOutputStream().write(JsonUtil.toJson(body).getBytes(StandardCharsets.UTF_8));
  }
}
