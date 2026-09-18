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

package com.github.habench.bench.tpcc;

/** Shared quiesce / pause state for orchestrated TPC-C runs. */
public final class TpccRuntime {
  public static volatile boolean paused = false;
  /** True when governor limits rate (target TPS and/or NOPM) — steady test. */
  public static volatile boolean rateLimited = false;
  /** Active orchestrated jTPCC instance (for drain/quiesce). */
  private static volatile jTPCC active;

  private TpccRuntime() {}

  public static void resetForRun() {
    paused = false;
    rateLimited = false;
    active = null;
  }

  public static void setRateLimited(boolean limited) {
    rateLimited = limited;
  }

  public static boolean isRateLimited() {
    return rateLimited;
  }

  public static void setActive(jTPCC instance) {
    active = instance;
  }

  public static jTPCC getActive() {
    return active;
  }

  public static void awaitUnpaused() throws InterruptedException {
    while (paused) {
      Thread.sleep(50L);
    }
  }

  /**
   * Wait until SUT queues and in-flight DB work are idle (or deadline). Used before HA
   * snapshots so commits finish and accounting stays aligned with row counts.
   */
  public static boolean awaitIdle(long deadlineMs) throws InterruptedException {
    while (System.currentTimeMillis() < deadlineMs) {
      jTPCC inst = active;
      if (inst == null || inst.systemUnderTest == null || inst.systemUnderTest.isIdle()) {
        return true;
      }
      Thread.sleep(50L);
    }
    jTPCC inst = active;
    return inst == null || inst.systemUnderTest == null || inst.systemUnderTest.isIdle();
  }
}
