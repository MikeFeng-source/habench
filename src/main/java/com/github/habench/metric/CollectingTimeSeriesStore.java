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

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * TimeSeriesStore that only buffers points for remote ingest (no long history).
 */
public final class CollectingTimeSeriesStore extends TimeSeriesStore {
  /** Drop oldest when the publisher stalls so memory cannot grow without bound. */
  static final int MAX_BUFFERED_POINTS = 8_000;

  private final ArrayList<Map<String, Object>> batch = new ArrayList<Map<String, Object>>();

  @Override
  public void record(String name, long timestampNanos, double value) {
    Map<String, Object> point = new LinkedHashMap<String, Object>();
    point.put("name", name);
    point.put("timestamp_nanos", Long.valueOf(timestampNanos));
    point.put("value", Double.valueOf(value));
    synchronized (batch) {
      batch.add(point);
      if (batch.size() > MAX_BUFFERED_POINTS) {
        int overflow = batch.size() - MAX_BUFFERED_POINTS;
        batch.subList(0, overflow).clear();
      }
    }
  }

  public List<Map<String, Object>> drain() {
    synchronized (batch) {
      if (batch.isEmpty()) {
        return Collections.emptyList();
      }
      List<Map<String, Object>> out = new ArrayList<Map<String, Object>>(batch);
      batch.clear();
      return out;
    }
  }
}
