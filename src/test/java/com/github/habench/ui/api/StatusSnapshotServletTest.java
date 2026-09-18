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

package com.github.habench.ui.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.github.habench.metric.BenchmarkMetrics;
import com.github.habench.ui.UiMetricsHub;

class StatusSnapshotServletTest {

  @AfterEach
  void tearDown() {
    BenchmarkMetrics.setMode(BenchmarkMetrics.Mode.NONE);
    UiMetricsHub.updateIngestedSnapshot(new LinkedHashMap<String, Object>());
  }

  @Test
  void prefersIngestedWhenLocalIdle() {
    Map<String, Object> remote = new LinkedHashMap<String, Object>();
    remote.put("mode", "SYSBENCH");
    remote.put("phase", "RUNNING");
    remote.put("tps", Double.valueOf(42.0));
    remote.put("now_ms", Long.valueOf(System.currentTimeMillis()));
    UiMetricsHub.updateIngestedSnapshot(remote);

    Map<String, Object> snap = StatusSnapshotServlet.resolveSnapshot();
    assertEquals("SYSBENCH", snap.get("mode"));
    assertEquals(42.0, ((Number) snap.get("tps")).doubleValue(), 0.001);
  }
}
