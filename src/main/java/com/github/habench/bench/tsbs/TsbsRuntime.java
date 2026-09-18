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

package com.github.habench.bench.tsbs;

/** Shared pacing / quiesce state for in-process TSBS loaders. */
public final class TsbsRuntime {
  public static volatile double thinkTimeMultiplier = 1.0;
  public static volatile double targetRowsPerSec = 0;
  public static volatile int workerCount = 1;
  public static volatile boolean paused = false;
  /** Set by {@link com.github.habench.bench.tsbs.TsbsLoadDriver#softReconnectWorkers()}. */
  private static volatile boolean reconnectRequested = false;

  private TsbsRuntime() {}

  public static void resetForRun(double configuredTargetRowsPerSec, int workers) {
    thinkTimeMultiplier = 1.0;
    targetRowsPerSec = configuredTargetRowsPerSec;
    workerCount = Math.max(1, workers);
    paused = false;
    reconnectRequested = false;
  }

  /** Optional: drop sticky JDBC connection on next batch (not used on chaos inject). */
  public static void requestReconnect() {
    reconnectRequested = true;
  }

  public static boolean consumeReconnectRequest() {
    if (!reconnectRequested) {
      return false;
    }
    reconnectRequested = false;
    return true;
  }

  public static boolean isRatePacingEnabled() {
    return targetRowsPerSec > 0 && workerCount > 0;
  }

  public static void awaitUnpaused() throws InterruptedException {
    while (paused) {
      Thread.sleep(50L);
    }
  }

  /**
   * Pace after a successful insert batch so aggregate row rate tracks
   * {@link #targetRowsPerSec} (adjusted by {@link #thinkTimeMultiplier}).
   */
  public static void paceAfterBatch(int batchRows, long batchStartNano) throws InterruptedException {
    awaitUnpaused();
    if (batchRows <= 0) {
      return;
    }
    if (!isRatePacingEnabled()) {
      double mult = thinkTimeMultiplier;
      if (mult > 1.01) {
        Thread.sleep((long) Math.min(5_000L, mult));
      }
      return;
    }
    long targetNs = (long) (1_000_000_000.0 * batchRows * workerCount * thinkTimeMultiplier
        / targetRowsPerSec);
    long elapsedNs = System.nanoTime() - batchStartNano;
    long sleepNs = targetNs - elapsedNs;
    if (sleepNs > 1_000_000L) {
      long sleepMs = sleepNs / 1_000_000L;
      int nano = (int) (sleepNs % 1_000_000L);
      Thread.sleep(sleepMs, nano);
    }
  }
}
