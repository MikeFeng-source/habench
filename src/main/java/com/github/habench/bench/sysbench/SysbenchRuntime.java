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

package com.github.habench.bench.sysbench;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import com.github.habench.control.experiment.SysbenchConfig;

public final class SysbenchRuntime {
  public static volatile double thinkTimeMultiplier = 1.0;
  public static volatile double targetTps = 0;
  public static volatile int workerCount = 0;

  private static final ConcurrentHashMap<String, AtomicInteger> insertIds =
      new ConcurrentHashMap<String, AtomicInteger>();

  private SysbenchRuntime() {}

  public static void resetForRun(double configuredTargetTps, int threads) {
    thinkTimeMultiplier = 1.0;
    targetTps = configuredTargetTps;
    workerCount = Math.max(1, threads);
    insertIds.clear();
  }

  public static void resetInsertIds() {
    insertIds.clear();
  }

  public static int nextInsertId(SysbenchConfig config, String table) {
    AtomicInteger seq = insertIds.computeIfAbsent(table,
        k -> new AtomicInteger(config.getTableSize()));
    return seq.incrementAndGet();
  }

  /** Target nanoseconds between transactions for one worker at {@link #targetTps}. */
  public static long baseIntervalNanos() {
    if (targetTps <= 0 || workerCount <= 0) {
      return 0L;
    }
    return (long) (1_000_000_000.0 * workerCount / targetTps);
  }

  public static boolean isRatePacingEnabled() {
    return targetTps > 0 && workerCount > 0;
  }
}
