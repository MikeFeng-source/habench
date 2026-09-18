/*
 * Copyright 2026 habench Contributors
 */
package com.github.habench.ui.api;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.github.habench.ui.JsonUtil;
import com.github.habench.ui.cluster.ClusterMetricsConfig;

public class ClusterStatementsServlet extends HttpServlet {
  private static final long serialVersionUID = 1L;
  private static final int CONNECT_MS = 5000;
  private static final int READ_MS = 60000;

  @Override
  protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    resp.setContentType("application/json;charset=UTF-8");
    try {
      ClusterMetricsConfig.reload();
      String base = ClusterMetricsConfig.getHttpBase();
      URL url = new URL(base + "/_status/statements");
      HttpURLConnection conn = (HttpURLConnection) url.openConnection();
      conn.setConnectTimeout(CONNECT_MS);
      conn.setReadTimeout(READ_MS);
      conn.setRequestMethod("GET");
      int code = conn.getResponseCode();
      InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
      if (in == null) {
        resp.setStatus(HttpServletResponse.SC_BAD_GATEWAY);
        resp.getOutputStream().write("{\"error\":\"empty response\"}".getBytes(StandardCharsets.UTF_8));
        return;
      }
      byte[] buf = readAll(in);
      if (code >= 400) {
        resp.setStatus(HttpServletResponse.SC_BAD_GATEWAY);
        resp.getOutputStream().write(buf);
        return;
      }
      resp.getOutputStream().write(buf);
    } catch (Exception e) {
      resp.setStatus(HttpServletResponse.SC_BAD_GATEWAY);
      resp.getOutputStream().write(
          JsonUtil.toJson(java.util.Collections.singletonMap("error", e.getMessage()))
              .getBytes(StandardCharsets.UTF_8));
    }
  }

  private static byte[] readAll(InputStream in) throws IOException {
    java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
    byte[] chunk = new byte[8192];
    int n;
    while ((n = in.read(chunk)) >= 0) {
      out.write(chunk, 0, n);
    }
    return out.toByteArray();
  }
}
