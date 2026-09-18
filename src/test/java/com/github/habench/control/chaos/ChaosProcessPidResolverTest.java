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

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

class ChaosProcessPidResolverTest {

  @Test
  void processNameAloneSkipsPidProbe() throws Exception {
    ChaosBladeEndpoint ep = new ChaosBladeEndpoint("blade", false, "", "root", 22, "", "kwbase");
    List<String> pids = ChaosProcessPidResolver.resolvePids(ep, 0, "", Collections.emptyList(),
        "kwbase");
    assertTrue(pids.isEmpty(), "blade --process path should not require host PID probe");
  }

  @Test
  void noResolutionMethodReturnsEmpty() throws Exception {
    ChaosBladeEndpoint ep = new ChaosBladeEndpoint("blade", false, "", "root", 22, "", "");
    List<String> pids = ChaosProcessPidResolver.resolvePids(ep, 0, "", Collections.emptyList(), "");
    assertTrue(pids.isEmpty());
  }
}
