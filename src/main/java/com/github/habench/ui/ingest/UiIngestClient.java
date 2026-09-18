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

package com.github.habench.ui.ingest;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.metric.BenchmarkMetrics;
import com.github.habench.metric.CollectingTimeSeriesStore;
import com.github.habench.ui.ApiAuthFilter;
import com.github.habench.ui.JsonUtil;
import com.github.habench.ui.UIServerHolder;
import com.github.habench.ui.UiServerConfig;

/**
 * Pushes metrics + experiment state from a standalone experiment JVM to the UI process.
 */
public final class UiIngestClient {
  private static final Logger log = LogManager.getLogger(UiIngestClient.class);

  public static final String ENV_UI_URL = "HABENCH_UI_URL";
  public static final String ENV_UI_INGEST = "HABENCH_UI_INGEST";

  private static final Object LOCK = new Object();
  private static volatile UiIngestClient instance;

  private final String baseUrl;
  private final String token;
  private final HttpClient http;
  private final CollectingTimeSeriesStore collector = new CollectingTimeSeriesStore();
  private Thread publisherThread;
  private volatile boolean running;

  private UiIngestClient(String baseUrl, String token) {
    this.baseUrl = trimSlash(baseUrl);
    this.token = token != null && !token.trim().isEmpty() ? token.trim() : null;
    this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
  }

  /**
   * Starts remote ingest when UI URL is set and this process is not the UI server itself.
   */
  public static void maybeStart() {
    synchronized (LOCK) {
      if (instance != null) {
        return;
      }
      if (UIServerHolder.isStandaloneActive()) {
        log.info("UiIngestClient skipped: running inside UI process");
        return;
      }
      String url = System.getenv(ENV_UI_URL);
      if (url == null || url.trim().isEmpty()) {
        url = "http://127.0.0.1:8080";
      }
      String ingest = System.getenv(ENV_UI_INGEST);
      if (ingest != null && ("0".equals(ingest) || "false".equalsIgnoreCase(ingest)
          || "off".equalsIgnoreCase(ingest))) {
        log.info("UiIngestClient disabled via {}", ENV_UI_INGEST);
        return;
      }
      if (!isUiReachable(url.trim())) {
        log.warn("UiIngestClient: UI not reachable at {} — realtime charts unavailable", url);
        return;
      }
      String token = System.getenv(UiServerConfig.ENV_TOKEN);
      instance = new UiIngestClient(url.trim(), token);
      instance.start();
      log.info("UiIngestClient pushing metrics/state to {}", instance.baseUrl);
    }
  }

  public static void stop() {
    synchronized (LOCK) {
      if (instance != null) {
        instance.shutdown();
        instance = null;
      }
    }
  }

  public static UiIngestClient get() {
    return instance;
  }

  public void publishExperimentState(Map<String, Object> state) {
    if (state == null) {
      return;
    }
    try {
      postJson("/api/experiments/ingest", state);
    } catch (Exception e) {
      log.debug("UiIngestClient experiment ingest failed: {}", e.getMessage());
    }
  }

  private void start() {
    running = true;
    publisherThread = new Thread(this::loop, "habench-ui-ingest");
    publisherThread.setDaemon(true);
    publisherThread.start();
  }

  private void shutdown() {
    running = false;
    if (publisherThread != null) {
      publisherThread.interrupt();
      try {
        publisherThread.join(2000);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
    flushOnce();
  }

  private void loop() {
    while (running) {
      try {
        Thread.sleep(2000L);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return;
      }
      flushOnce();
    }
  }

  private void flushOnce() {
    try {
      long nowNanos = System.currentTimeMillis() * 1_000_000L;
      BenchmarkMetrics.flushToStore(collector, nowNanos);
      List<Map<String, Object>> series = collector.drain();
      Map<String, Object> body = new LinkedHashMap<String, Object>();
      body.put("timestamp_nanos", Long.valueOf(nowNanos));
      body.put("mode", BenchmarkMetrics.getMode().name());
      body.put("snapshot", BenchmarkMetrics.snapshot());
      body.put("statements", com.github.habench.metric.JdbcStatementMetrics.snapshotRows());
      body.put("series", series);
      postJson("/api/metrics/ingest", body);
    } catch (Exception e) {
      log.debug("UiIngestClient metrics ingest failed: {}", e.getMessage());
    }
  }

  private void postJson(String path, Object body) throws IOException, InterruptedException {
    String json = JsonUtil.toJson(body);
    HttpRequest.Builder b = HttpRequest.newBuilder()
        .uri(URI.create(baseUrl + path))
        .timeout(Duration.ofSeconds(5))
        .header("Content-Type", "application/json;charset=UTF-8")
        .POST(HttpRequest.BodyPublishers.ofString(json));
    if (token != null) {
      b.header("Authorization", "Bearer " + token);
      b.header(ApiAuthFilter.HEADER_TOKEN, token);
    }
    HttpResponse<String> resp = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    if (resp.statusCode() >= 300) {
      throw new IOException("HTTP " + resp.statusCode() + " " + resp.body());
    }
  }

  private static boolean isUiReachable(String baseUrl) {
    try {
      HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
      HttpRequest req = HttpRequest.newBuilder()
          .uri(URI.create(trimSlash(baseUrl) + "/api/experiments/status"))
          .timeout(Duration.ofSeconds(2))
          .GET()
          .build();
      HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
      return resp.statusCode() >= 200 && resp.statusCode() < 500;
    } catch (Exception e) {
      return false;
    }
  }

  private static String trimSlash(String url) {
    String u = url.trim();
    while (u.endsWith("/")) {
      u = u.substring(0, u.length() - 1);
    }
    return u;
  }
}
