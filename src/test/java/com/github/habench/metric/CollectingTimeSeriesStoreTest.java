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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class CollectingTimeSeriesStoreTest {

  @Test
  void drainsRecordedPoints() {
    CollectingTimeSeriesStore store = new CollectingTimeSeriesStore();
    store.record("jdbc.driver.tps", 1000L, 12.5);
    store.record("jdbc.driver.tps", 2000L, 13.0);

    List<Map<String, Object>> batch = store.drain();
    assertEquals(2, batch.size());
    assertEquals("jdbc.driver.tps", batch.get(0).get("name"));
    assertEquals(12.5, ((Number) batch.get(0).get("value")).doubleValue(), 0.001);
    assertTrue(store.drain().isEmpty());
  }

  @Test
  void dropsOldestWhenBufferExceedsCap() {
    CollectingTimeSeriesStore store = new CollectingTimeSeriesStore();
    int cap = CollectingTimeSeriesStore.MAX_BUFFERED_POINTS;
    for (int i = 0; i < cap + 100; i++) {
      store.record("m", i, i);
    }
    List<Map<String, Object>> batch = store.drain();
    assertEquals(cap, batch.size());
    assertEquals(100L, ((Number) batch.get(0).get("timestamp_nanos")).longValue());
  }
}
