/*
 * Copyright 2026 habench Contributors
 */
package com.github.habench.ui.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.github.habench.ui.JsonUtil;
import com.github.habench.ui.cluster.ClusterMetricsClient;
import com.github.habench.ui.api.TimeSeriesDtos.QueryRequest;

public class ClusterTsQueryServlet extends HttpServlet {
  private static final long serialVersionUID = 1L;

  @Override
  protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    resp.setContentType("application/json;charset=UTF-8");
    resp.setCharacterEncoding("UTF-8");
    try {
      QueryRequest request = JsonUtil.fromJson(JsonUtil.readBody(req.getReader()), QueryRequest.class);
      if (request == null) {
        resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        resp.getOutputStream().write(
            JsonUtil.toJson(Collections.singletonMap("error", "empty body"))
                .getBytes(StandardCharsets.UTF_8));
        return;
      }
      String kwBody = buildKwbaseQueryJson(request);
      String result = ClusterMetricsClient.postTsQuery(kwBody);
      resp.getOutputStream().write(result.getBytes(StandardCharsets.UTF_8));
    } catch (Exception e) {
      resp.setStatus(HttpServletResponse.SC_BAD_GATEWAY);
      resp.getOutputStream().write(
          JsonUtil.toJson(Collections.singletonMap("error", e.getMessage()))
              .getBytes(StandardCharsets.UTF_8));
    }
  }

  private static String buildKwbaseQueryJson(QueryRequest request) {
    long start = request.start_nanos > 0 ? request.start_nanos : 0;
    long end = request.end_nanos > 0 ? request.end_nanos : System.currentTimeMillis() * 1_000_000L;
    long sample = request.sample_nanos > 0 ? request.sample_nanos : 10_000_000_000L;

    StringBuilder queries = new StringBuilder();
    if (request.queries != null) {
      for (TimeSeriesDtos.QuerySpec spec : request.queries) {
        if (spec == null || spec.name == null) {
          continue;
        }
        if (queries.length() > 0) {
          queries.append(",");
        }
        queries.append(buildQueryObject(spec));
      }
    }
    if (queries.length() == 0) {
      queries.append(buildSqlDmlQuery("cr.node.sql.select.count"));
      queries.append(",");
      queries.append(buildSqlDmlQuery("cr.node.sql.insert.count"));
      queries.append(",");
      queries.append(buildSqlDmlQuery("cr.node.sql.update.count"));
      queries.append(",");
      queries.append(buildSqlDmlQuery("cr.node.sql.delete.count"));
    }
    return "{\"start_nanos\":" + start + ",\"end_nanos\":" + end + ",\"sample_nanos\":" + sample
        + ",\"queries\":[" + queries + "]}";
  }

  private static String buildQueryObject(TimeSeriesDtos.QuerySpec spec) {
    String name = spec.name.replace("\"", "\\\"");
    if (name.startsWith("cr.node.sql.") && name.endsWith(".count")) {
      return buildSqlDmlQuery(name);
    }
    if (name.contains("latency")) {
      return "{\"name\":\"" + name + "\",\"downsampler\":\"MAX\",\"source_aggregator\":\"MAX\"}";
    }
    return "{\"name\":\"" + name + "\"}";
  }

  private static String buildSqlDmlQuery(String metricName) {
    return "{\"name\":\"" + metricName + "\",\"downsampler\":\"AVG\",\"source_aggregator\":\"SUM\","
        + "\"derivative\":\"NON_NEGATIVE_DERIVATIVE\"}";
  }
}
