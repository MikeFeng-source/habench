package com.github.habench.ui.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.github.habench.metric.JdbcStatementMetrics;
import com.github.habench.ui.JsonUtil;
import com.github.habench.ui.UiMetricsHub;

public class DriverStatementsServlet extends HttpServlet {
  private static final long serialVersionUID = 1L;

  @Override
  protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    resp.setContentType("application/json;charset=UTF-8");
    resp.setCharacterEncoding("UTF-8");
    Map<String, Object> body = new LinkedHashMap<String, Object>();
    List<Map<String, Object>> local = JdbcStatementMetrics.snapshotRows();
    List<Map<String, Object>> remote = UiMetricsHub.getIngestedStatements();
    // Prefer live ingest while the experiment JVM is pushing. After COMPLETED the
    // snapshot goes idle (not "fresh"), but UiMetricsHub retains last statement
    // rows for post-run reports — do not fall back to empty local driver metrics.
    if (UiMetricsHub.isIngestedSnapshotFresh()) {
      body.put("source", "ingest");
      body.put("rows", remote != null ? remote : Collections.emptyList());
    } else if (remote != null && !remote.isEmpty()) {
      body.put("source", "ingest-retained");
      body.put("rows", remote);
    } else {
      body.put("source", "driver");
      body.put("rows", local != null ? local : Collections.emptyList());
    }
    resp.getOutputStream().write(JsonUtil.toJson(body).getBytes(StandardCharsets.UTF_8));
  }
}
