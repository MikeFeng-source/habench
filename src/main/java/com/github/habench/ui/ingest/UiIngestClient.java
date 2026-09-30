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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.metric.BenchmarkMetrics;
import com.github.habench.metric.CollectingTimeSeriesStore;
import com.github.habench.metric.JdbcStatementMetrics;
import com.github.habench.ui.ApiAuthFilter;
import com.github.habench.ui.JsonUtil;
import com.github.habench.ui.UIServerHolder;
import com.github.habench.ui.UiServerConfig;

/**
 * Pushes metrics + experiment state from a standalone experiment JVM to the UI process.
 * <p>
 * Ingest failures (including OOM while serializing) must never fail the experiment:
 * catch {@link Throwable}, bound payload size, and keep the publisher soft-fail.
 */
public final class UiIngestClient {
  private static final Logger log = LogManager.getLogger(UiIngestClient.class);

  public static final String ENV_UI_URL = "HABENCH_UI_URL";
  public static final String ENV_UI_INGEST = "HABENCH_UI_INGEST";

  /** Soft cap on series points per flush (collector also self-caps). */
  static final int MAX_SERIES_PER_FLUSH = 4_000;
  /**
   * Soft cap on JSON body chars. Java string/array hard limit is ~Integer.MAX_VALUE;
   * stay well below so Gson cannot hit "Requested array size exceeds VM limit".
   */
  static final int MAX_JSON_CHARS = 8 * 1024 * 1024;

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
    } catch (Throwable e) {
      log.debug("UiIngestClient experiment ingest failed: {}", e.toString());
    }
  }

  private void start() {
    running = true;
    publisherThread = new Thread(this::loop, "habench-ui-ingest");
    publisherThread.setDaemon(true);
    publisherThread.setUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
      @Override
      public void uncaughtException(Thread t, Throwable e) {
        log.warn("UiIngestClient publisher died (experiment continues): {}", e.toString());
      }
    });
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
    // Final flush is best-effort; never let ingest errors escape to ExperimentRunner.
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
      if (series.size() > MAX_SERIES_PER_FLUSH) {
        series = new ArrayList<Map<String, Object>>(
            series.subList(series.size() - MAX_SERIES_PER_FLUSH, series.size()));
      }
      Map<String, Object> body = new LinkedHashMap<String, Object>();
      body.put("timestamp_nanos", Long.valueOf(nowNanos));
      body.put("mode", BenchmarkMetrics.getMode().name());
      body.put("snapshot", BenchmarkMetrics.snapshot());
      // Cap statement rows so fingerprint bugs cannot rebuild a multi-GB payload.
      body.put("statements", JdbcStatementMetrics.snapshotRows());
      body.put("series", series);
      postJson("/api/metrics/ingest", body);
    } catch (Throwable e) {
      // OutOfMemoryError is Error, not Exception — must catch Throwable.
      log.warn("UiIngestClient metrics ingest failed (ignored): {}", e.toString());
      try {
        collector.drain();
      } catch (Throwable ignored) {
        // keep soft-fail
      }
    }
  }

  private void postJson(String path, Object body) throws IOException, InterruptedException {
    String json = JsonUtil.toJson(body);
    if (json != null && json.length() > MAX_JSON_CHARS) {
      // Drop statements first (usually the bulk), keep snapshot + truncated series.
      if (body instanceof Map) {
        @SuppressWarnings("unchecked")
        Map<String, Object> map = (Map<String, Object>) body;
        map.put("statements", java.util.Collections.emptyList());
        Object seriesObj = map.get("series");
        if (seriesObj instanceof List && ((List<?>) seriesObj).size() > 64) {
          @SuppressWarnings("unchecked")
          List<Map<String, Object>> series = (List<Map<String, Object>>) seriesObj;
          map.put("series", new ArrayList<Map<String, Object>>(
              series.subList(Math.max(0, series.size() - 64), series.size())));
        }
        json = JsonUtil.toJson(map);
      }
      if (json != null && json.length() > MAX_JSON_CHARS) {
        throw new IOException("metrics ingest payload too large (" + json.length()
            + " chars); skipped");
      }
      log.warn("UiIngestClient truncated oversized metrics payload before POST");
    }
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
