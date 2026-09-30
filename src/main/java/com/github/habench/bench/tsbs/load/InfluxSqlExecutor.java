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

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/**
 * Executes InfluxDB 3.x SQL / line-protocol over HTTP.
 * <p>
 * Uses a shared {@link HttpClient} so keep-alive connections are reused across
 * concurrent {@code write_lp} calls (critical for TSBS write throughput).
 */
public final class InfluxSqlExecutor {
  /** Shared client — thread-safe, connection-pooling under HTTP/1.1. */
  private static final HttpClient HTTP = HttpClient.newBuilder()
      .connectTimeout(Duration.ofSeconds(30))
      .version(HttpClient.Version.HTTP_1_1)
      .followRedirects(HttpClient.Redirect.NORMAL)
      .build();

  private InfluxSqlExecutor() {}

  public static void execSql(List<JdbcConnectionInfo> endpoints, String dbName, String sql)
      throws Exception {
    JdbcConnectionInfo ep = endpoints.get(0);
    String baseUrl = normalizeBaseUrl(ep.getUrl());
    String token = ep.getPassword() != null ? ep.getPassword() : "";
    long start = System.nanoTime();
    try {
      byte[] payload = jsonBody(dbName, sql).getBytes(StandardCharsets.UTF_8);
      HttpRequest.Builder b = HttpRequest.newBuilder()
          .uri(URI.create(baseUrl + "/api/v3/query_sql"))
          .timeout(Duration.ofSeconds(300))
          .header("Content-Type", "application/json")
          .header("Accept", "application/json")
          .POST(HttpRequest.BodyPublishers.ofByteArray(payload));
      if (!token.isEmpty()) {
        b.header("Authorization", "Bearer " + token);
      }
      HttpResponse<String> resp = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
      long latencyMs = Math.max(0L, (System.nanoTime() - start) / 1_000_000L);
      if (resp.statusCode() >= 400) {
        JdbcStatementMetrics.record(sql, latencyMs, true, 0);
        throw new IllegalStateException(
            "InfluxDB SQL failed HTTP " + resp.statusCode() + ": " + resp.body());
      }
      String body = resp.body() != null ? resp.body() : "";
      JdbcStatementMetrics.record(sql, latencyMs, false, 0,
          JdbcStatementMetrics.estimateSqlBytesIn(sql), body.length());
    } catch (Exception e) {
      long latencyMs = Math.max(0L, (System.nanoTime() - start) / 1_000_000L);
      JdbcStatementMetrics.record(sql, latencyMs, true, 0);
      throw e;
    }
  }

  /** Builds {@code {"db":"...","q":"...","format":"jsonl"}} for /api/v3/query_sql. */
  public static String jsonBody(String dbName, String sql) {
    return "{\"db\":\"" + jsonEscape(dbName) + "\",\"q\":\"" + jsonEscape(sql)
        + "\",\"format\":\"jsonl\"}";
  }

  private static String jsonEscape(String value) {
    if (value == null) {
      return "";
    }
    StringBuilder sb = new StringBuilder(value.length() + 16);
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      switch (c) {
        case '\\':
          sb.append("\\\\");
          break;
        case '"':
          sb.append("\\\"");
          break;
        case '\n':
          sb.append("\\n");
          break;
        case '\r':
          sb.append("\\r");
          break;
        case '\t':
          sb.append("\\t");
          break;
        default:
          if (c < 0x20) {
            sb.append(String.format("\\u%04x", (int) c));
          } else {
            sb.append(c);
          }
      }
    }
    return sb.toString();
  }

  public static void execQuery(List<JdbcConnectionInfo> endpoints, String dbName, String sql)
      throws Exception {
    execSql(endpoints, dbName, sql);
  }

  /**
   * Writes Influx line protocol to {@code /api/v3/write_lp} (precision=ms).
   * InfluxDB 3 Core does not accept SQL {@code INSERT} via {@code /api/v3/query_sql}.
   * Safe for concurrent callers (shared {@link HttpClient}).
   */
  public static void writeLineProtocol(List<JdbcConnectionInfo> endpoints, String dbName,
      String lineProtocol) throws Exception {
    JdbcConnectionInfo ep = endpoints.get(0);
    String baseUrl = normalizeBaseUrl(ep.getUrl());
    String token = ep.getPassword() != null ? ep.getPassword() : "";
    long start = System.nanoTime();
    try {
      byte[] payload = lineProtocol.getBytes(StandardCharsets.UTF_8);
      HttpRequest.Builder b = HttpRequest.newBuilder()
          .uri(URI.create(baseUrl + "/api/v3/write_lp?db=" + urlEncode(dbName) + "&precision=ms"))
          .timeout(Duration.ofSeconds(300))
          .header("Content-Type", "text/plain; charset=utf-8")
          .POST(HttpRequest.BodyPublishers.ofByteArray(payload));
      if (!token.isEmpty()) {
        b.header("Authorization", "Bearer " + token);
      }
      HttpResponse<String> resp = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
      long latencyMs = Math.max(0L, (System.nanoTime() - start) / 1_000_000L);
      if (resp.statusCode() >= 400) {
        JdbcStatementMetrics.record("write_lp", latencyMs, true, 0);
        throw new IllegalStateException(
            "InfluxDB write_lp failed HTTP " + resp.statusCode() + ": " + resp.body());
      }
      JdbcStatementMetrics.record("write_lp", latencyMs, false, 0, payload.length, 0);
    } catch (Exception e) {
      long latencyMs = Math.max(0L, (System.nanoTime() - start) / 1_000_000L);
      JdbcStatementMetrics.record("write_lp", latencyMs, true, 0);
      throw e;
    }
  }

  private static String urlEncode(String value) {
    try {
      return URLEncoder.encode(value, "UTF-8");
    } catch (Exception e) {
      return value;
    }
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
}
