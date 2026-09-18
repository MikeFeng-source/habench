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

package com.github.habench.control.ha;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class RecoveryDetectorTest {

  @Test
  void computeRtoMsZeroWhenNoDegradation() {
    long inject = 1_000_000L;
    assertEquals(0L, RecoveryDetector.computeRtoMs(inject, -1L, inject));
  }

  @Test
  void computeRtoMsFromInjectToConfirmedRecovery() {
    long inject = 1_000_000L;
    long degraded = inject + 2_000L;
    long recovered = inject + 45_000L;
    assertEquals(45_000L, RecoveryDetector.computeRtoMs(inject, degraded, recovered));
  }

  @Test
  void computeRtoMsFromResult() {
    long inject = 5_000L;
    RecoveryResult ok = new RecoveryResult(true, inject + 1_000L, inject + 20_000L, "ok");
    assertEquals(20_000L, RecoveryDetector.computeRtoMs(inject, ok));
    RecoveryResult noDip = new RecoveryResult(true, -1L, inject, "no dip");
    assertEquals(0L, RecoveryDetector.computeRtoMs(inject, noDip));
    RecoveryResult fail = new RecoveryResult(false, inject + 1_000L, -1L, "timeout");
    assertEquals(-1L, RecoveryDetector.computeRtoMs(inject, fail));
  }

  @Test
  void slidingWindowAveragesFifo() {
    RecoveryDetector.SlidingWindow window = new RecoveryDetector.SlidingWindow(3);
    window.add(10);
    window.add(20);
    window.add(30);
    assertEquals(20.0, window.average(), 0.001);
    window.add(40);
    assertEquals(30.0, window.average(), 0.001);
  }
}
