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

package com.github.habench.control.experiment;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ChaosConfigRecoverVerifyTimeoutTest {

  @Test
  void defaultRecoverVerifyTimeoutIs180() {
    ChaosConfig chaos = new ChaosConfig();
    assertEquals(0, chaos.getRecoverVerifyTimeoutSec());
    assertEquals(180, chaos.resolveRecoverVerifyTimeoutSec());
  }

  @Test
  void explicitRecoverVerifyTimeoutWins() {
    ChaosConfig chaos = new ChaosConfig();
    chaos.setRecoverVerifyTimeoutSec(120);
    assertEquals(120, chaos.resolveRecoverVerifyTimeoutSec());
  }
}
