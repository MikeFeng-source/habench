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

import com.github.habench.bench.tsbs.ShigSchema;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Heavy-industry simulator. {@code scale} is the machine count; each machine
 * emits one point per interval on {@code cnc}, {@code electmeter}, and {@code tighten}.
 */
public final class ShigSimulator {
  private final List<DevopsHost> hosts;
  private final Random[] rngs;
  private final int orderQuantity;
  private final long startMs;
  private final long endMs;
  private final long intervalMs;

  public ShigSimulator(int scale, long seed, String timestampStart, String timestampEnd,
      String logInterval, int orderQuantity) {
    this.hosts = new ArrayList<DevopsHost>(scale);
    this.rngs = new Random[scale];
    for (int i = 0; i < scale; i++) {
      hosts.add(new DevopsHost(i, seed));
      rngs[i] = new Random(seed ^ (i + 17L));
    }
    this.orderQuantity = orderQuantity > 0 ? orderQuantity : scale;
    this.startMs = CpuOnlySimulator.parseInstant(timestampStart);
    this.endMs = CpuOnlySimulator.parseInstant(timestampEnd);
    this.intervalMs = CpuOnlySimulator.parseIntervalMs(logInterval);
    if (intervalMs <= 0) {
      throw new IllegalArgumentException("log-interval must be positive");
    }
    if (endMs <= startMs) {
      throw new IllegalArgumentException("timestamp-end must be after timestamp-start");
    }
  }

  public long estimatedPoints() {
    long epochs = (endMs - startMs) / intervalMs;
    return epochs * hosts.size() * ShigSchema.TABLES.length;
  }

  public void forEachPoint(Consumer<TsbsPoint> consumer) {
    for (int batchStart = 0; batchStart < hosts.size(); batchStart += orderQuantity) {
      int batchEnd = Math.min(batchStart + orderQuantity, hosts.size());
      for (long ts = startMs; ts < endMs; ts += intervalMs) {
        long tick = (ts - startMs) / intervalMs;
        for (int h = batchStart; h < batchEnd; h++) {
          for (String table : ShigSchema.TABLES) {
            consumer.accept(new TsbsPoint(
                table, ts, ShigSchema.next(table, rngs[h], h, tick), hosts.get(h)));
          }
        }
      }
    }
  }
}
