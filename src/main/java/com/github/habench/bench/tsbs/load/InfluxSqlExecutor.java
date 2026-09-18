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

package com.github.habench.bench.tsbs.load;

import com.github.habench.bench.util.JdbcConnectionInfo;
import com.github.habench.metric.JdbcStatementMetrics;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Executes InfluxDB 3.x SQL over HTTP ({@code /api/v3/query_sql}). */
public final class InfluxSqlExecutor {
  private static final Logger log = LogManager.getLogger(InfluxSqlExecutor.class);

  private InfluxSqlExecutor() {}

  public static void execSql(List<JdbcConnectionInfo> endpoints, String dbName, String sql)
      throws Exception {
    JdbcConnectionInfo ep = endpoints.get(0);
    String baseUrl = normalizeBaseUrl(ep.getUrl());
    String token = ep.getPassword() != null ? ep.getPassword() : "";
    long start = System.nanoTime();
    HttpURLConnection conn = null;
    try {
      URL url = new URL(baseUrl + "/api/v3/query_sql?db=" + urlEncode(dbName)
          + "&format=jsonl&q=" + urlEncode(sql));
      conn = (HttpURLConnection) url.openConnection();
      conn.setRequestMethod("POST");
      conn.setConnectTimeout(30_000);
      conn.setReadTimeout(300_000);
      conn.setDoOutput(true);
      if (!token.isEmpty()) {
        conn.setRequestProperty("Authorization", "Bearer " + token);
      }
      conn.setRequestProperty("Accept", "application/json");
      try (OutputStream out = conn.getOutputStream()) {
        out.write(new byte[0]);
      }
      int code = conn.getResponseCode();
      String body = readBody(conn);
      long latencyMs = Math.max(0L, (System.nanoTime() - start) / 1_000_000L);
      if (code >= 400) {
        JdbcStatementMetrics.record(sql, latencyMs, true, 0);
        throw new IllegalStateException("InfluxDB SQL failed HTTP " + code + ": " + body);
      }
      JdbcStatementMetrics.record(sql, latencyMs, false, 0,
          JdbcStatementMetrics.estimateSqlBytesIn(sql), body.length());
    } catch (Exception e) {
      long latencyMs = Math.max(0L, (System.nanoTime() - start) / 1_000_000L);
      JdbcStatementMetrics.record(sql, latencyMs, true, 0);
      throw e;
    } finally {
      if (conn != null) {
        conn.disconnect();
      }
    }
  }

  public static void execQuery(List<JdbcConnectionInfo> endpoints, String dbName, String sql)
      throws Exception {
    execSql(endpoints, dbName, sql);
  }

  public static String normalizeBaseUrl(String raw) {
    if (raw == null || raw.trim().isEmpty()) {
      return "http://127.0.0.1:8181";
    }
    String url = raw.trim();
    if (url.startsWith("jdbc:influxdb:")) {
      url = url.substring("jdbc:influxdb:".length());
    }
    while (url.endsWith("/")) {
      url = url.substring(0, url.length() - 1);
    }
    if (!url.startsWith("http://") && !url.startsWith("https://")) {
      url = "http://" + url;
    }
    return url;
  }

  private static String readBody(HttpURLConnection conn) throws Exception {
    BufferedReader reader = new BufferedReader(new InputStreamReader(
        conn.getResponseCode() >= 400 ? conn.getErrorStream() : conn.getInputStream(),
        StandardCharsets.UTF_8));
    StringBuilder sb = new StringBuilder();
    String line;
    while ((line = reader.readLine()) != null) {
      sb.append(line).append('\n');
    }
    return sb.toString();
  }

  private static String urlEncode(String value) {
    try {
      return java.net.URLEncoder.encode(value, "UTF-8");
    } catch (Exception e) {
      log.warn("url encode failed: {}", e.getMessage());
      return value;
    }
  }
}
