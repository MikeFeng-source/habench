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

package com.github.habench.control.chaos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ChaosBladeRunnerTest {

  @Test
  void acceptsOneShotKillSuccessStatus() {
    String out = "{\"code\":200,\"success\":true,\"result\":{\"Uid\":\"8787b760f7532e55\","
        + "\"Command\":\"process\",\"SubCommand\":\"kill\","
        + "\"Flag\":\" --process=kwbase --signal=9\",\"Status\":\"Success\",\"Error\":\"\"}}";
    assertEquals("Success", ChaosBladeRunner.parseExperimentStatus(out));
    assertTrue(ChaosBladeRunner.isAcceptableCreateStatus(out));
  }

  @Test
  void acceptsContinuousRunningStatus() {
    String out = "{\"code\":200,\"success\":true,\"result\":{\"Uid\":\"abc\","
        + "\"Status\":\"Running\",\"Error\":\"\"}}";
    assertTrue(ChaosBladeRunner.isAcceptableCreateStatus(out));
  }

  @Test
  void rejectsErrorStatus() {
    String out = "{\"code\":200,\"success\":true,\"result\":{\"Uid\":\"abc\","
        + "\"Status\":\"Error\",\"Error\":\"no process\"}}";
    assertFalse(ChaosBladeRunner.isAcceptableCreateStatus(out));
  }
}
