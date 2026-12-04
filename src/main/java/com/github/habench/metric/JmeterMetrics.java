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

package com.github.habench.metric;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** Metrics bridge for external JMeter industry scenes (TPS for Console / RTO). */
public final class JmeterMetrics {
  private static volatile String phase = "INIT";
  private static volatile String scene = "";
  private static volatile String lastMessage = "";
  private static final AtomicLong samplesOk = new AtomicLong();
  private static final AtomicLong samplesFail = new AtomicLong();
  private static volatile double tps = 0;
  private static volatile long lastSampleCount = 0;
  private static volatile long lastSampleMs = 0;

  private JmeterMetrics() {}

  public static void reset(String sceneId) {
    scene = sceneId != null ? sceneId : "";
    samplesOk.set(0);
    samplesFail.set(0);
    tps = 0;
    lastSampleCount = 0;
    lastSampleMs = System.currentTimeMillis();
    lastMessage = "";
    phase = "READY";
  }

  public static void setPhase(String newPhase) {
    phase = newPhase != null ? newPhase : "";
  }

  public static String getPhase() {
    return phase;
  }

  public static String getScene() {
    return scene;
  }

  public static void setMessage(String message) {
    lastMessage = message != null ? message : "";
  }

  /** Update cumulative sample counts and recompute recent TPS. */
  public static void recordSamples(long ok, long fail) {
    samplesOk.set(ok);
    samplesFail.set(fail);
    long total = ok + fail;
    long now = System.currentTimeMillis();
    if (lastSampleMs > 0 && total >= lastSampleCount) {
      double elapsedSec = Math.max(0.001, (now - lastSampleMs) / 1000.0);
      tps = MetricFormat.round1((total - lastSampleCount) / elapsedSec);
    }
    lastSampleCount = total;
    lastSampleMs = now;
  }

  public static void setTps(double value) {
    tps = MetricFormat.round1(value);
  }

  public static void flushToStore(TimeSeriesStore store, long timestampNanos) {
    store.record("jdbc.driver.tps", timestampNanos, MetricFormat.round1(tps));
    store.record("bmsql.jmeter.tps", timestampNanos, MetricFormat.round1(tps));
    store.record("bmsql.jmeter.samples.ok", timestampNanos, samplesOk.get());
    store.record("bmsql.jmeter.samples.fail", timestampNanos, samplesFail.get());
  }

  public static Map<String, Object> snapshot() {
    LinkedHashMap<String, Object> snap = new LinkedHashMap<String, Object>();
    snap.put("mode", "JMETER");
    snap.put("phase", phase);
    snap.put("jmeter_scene", scene);
    snap.put("jmeter_message", lastMessage);
    snap.put("tps", MetricFormat.round1(tps));
    snap.put("total_transactions", samplesOk.get());
    snap.put("total_errors", samplesFail.get());
    snap.put("sut_threads", 0);
    snap.put("warehouses", 0);
    snap.put("now_ms", System.currentTimeMillis());
    snap.put("test_kind", "steady");
    return snap;
  }
}
