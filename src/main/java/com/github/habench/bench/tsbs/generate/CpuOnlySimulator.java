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

package com.github.habench.bench.tsbs.generate;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** cpu-only use case simulator (Java port of tsbs devops cpu-only). */
public final class CpuOnlySimulator {
  private final List<DevopsHost> hosts;
  private final int orderQuantity;
  private final long startMs;
  private final long endMs;
  private final long intervalMs;

  public CpuOnlySimulator(int scale, long seed, String timestampStart, String timestampEnd,
      String logInterval, int orderQuantity) {
    this.hosts = new ArrayList<DevopsHost>(scale);
    for (int i = 0; i < scale; i++) {
      hosts.add(new DevopsHost(i, seed));
    }
    this.orderQuantity = orderQuantity > 0 ? orderQuantity : scale;
    this.startMs = parseInstant(timestampStart);
    this.endMs = parseInstant(timestampEnd);
    this.intervalMs = parseIntervalMs(logInterval);
    if (intervalMs <= 0) {
      throw new IllegalArgumentException("log-interval must be positive");
    }
    if (endMs <= startMs) {
      throw new IllegalArgumentException("timestamp-end must be after timestamp-start");
    }
  }

  public long estimatedPoints() {
    long epochs = (endMs - startMs) / intervalMs;
    return epochs * hosts.size();
  }

  public void forEachPoint(Consumer<TsbsPoint> consumer) {
    for (int batchStart = 0; batchStart < hosts.size(); batchStart += orderQuantity) {
      int batchEnd = Math.min(batchStart + orderQuantity, hosts.size());
      for (long ts = startMs; ts < endMs; ts += intervalMs) {
        for (int h = batchStart; h < batchEnd; h++) {
          consumer.accept(new TsbsPoint("cpu", ts, hosts.get(h).nextCpuMetrics(), hosts.get(h)));
        }
      }
    }
  }

  static long parseInstant(String raw) {
    try {
      return Instant.parse(raw).toEpochMilli();
    } catch (DateTimeParseException e) {
      throw new IllegalArgumentException("invalid RFC3339 timestamp: " + raw, e);
    }
  }

  static long parseIntervalMs(String raw) {
    if (raw == null || raw.isEmpty()) {
      return 10_000L;
    }
    String value = raw.trim().toLowerCase();
    if (value.endsWith("ms")) {
      return Long.parseLong(value.substring(0, value.length() - 2));
    }
    if (value.endsWith("s")) {
      return Long.parseLong(value.substring(0, value.length() - 1)) * 1000L;
    }
    if (value.endsWith("m")) {
      return Long.parseLong(value.substring(0, value.length() - 1)) * 60_000L;
    }
    return Long.parseLong(value) * 1000L;
  }
}
