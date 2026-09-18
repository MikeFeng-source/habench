/*
 * Copyright 2026 habench Contributors
 */
package com.github.habench.ui.cluster;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public final class ClusterMetricsClient {
  private static final int CONNECT_MS = 5000;
  private static final int READ_MS = 30000;

  private ClusterMetricsClient() {}

  public static String postTsQuery(String jsonBody) throws Exception {
    ClusterMetricsConfig.reload();
    String base = ClusterMetricsConfig.getHttpBase();
    URL url = new URL(base + "/ts/query");
    HttpURLConnection conn = (HttpURLConnection) url.openConnection();
    conn.setConnectTimeout(CONNECT_MS);
    conn.setReadTimeout(READ_MS);
    conn.setRequestMethod("POST");
    conn.setDoOutput(true);
    conn.setRequestProperty("Content-Type", "application/json;charset=UTF-8");
    byte[] payload = jsonBody.getBytes(StandardCharsets.UTF_8);
    conn.setRequestProperty("Content-Length", String.valueOf(payload.length));
    try (OutputStream out = conn.getOutputStream()) {
      out.write(payload);
    }
    int code = conn.getResponseCode();
    InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
    if (in == null) {
      throw new IOException("cluster metrics HTTP " + code + " (no body)");
    }
    ByteArrayOutputStream buf = new ByteArrayOutputStream();
    byte[] chunk = new byte[4096];
    int n;
    while ((n = in.read(chunk)) >= 0) {
      buf.write(chunk, 0, n);
    }
    String body = buf.toString(StandardCharsets.UTF_8.name());
    if (code >= 400) {
      throw new IOException("cluster metrics HTTP " + code + ": " + body);
    }
    return body;
  }
}
