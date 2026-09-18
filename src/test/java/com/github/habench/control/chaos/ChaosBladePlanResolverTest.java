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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.github.habench.control.experiment.ChaosBladeTarget;
import com.github.habench.control.experiment.ChaosConfig;

class ChaosBladePlanResolverTest {

  @Test
  void randomPickAvoidsPreviouslyUsedHosts() throws Exception {
    ChaosConfig config = multiHostConfig("10.0.0.1", "10.0.0.2", "10.0.0.3");
    Set<String> avoid = new HashSet<String>(Arrays.asList("root@10.0.0.1", "root@10.0.0.2"));
    for (int i = 0; i < 20; i++) {
      List<ChaosBladeInjectionJob> jobs = ChaosBladePlanResolver.resolveJobs(config, avoid);
      assertEquals(1, jobs.size());
      assertEquals("root@10.0.0.3", jobs.get(0).getEndpoint().label());
    }
  }

  @Test
  void randomPickFallsBackWhenAllHostsAvoided() throws Exception {
    ChaosConfig config = multiHostConfig("10.0.0.1", "10.0.0.2");
    Set<String> avoid = new HashSet<String>(Arrays.asList("root@10.0.0.1", "root@10.0.0.2"));
    Set<String> seen = new HashSet<String>();
    for (int i = 0; i < 30; i++) {
      List<ChaosBladeInjectionJob> jobs = ChaosBladePlanResolver.resolveJobs(config, avoid);
      assertEquals(1, jobs.size());
      seen.add(jobs.get(0).getEndpoint().label());
    }
    assertTrue(seen.contains("root@10.0.0.1") || seen.contains("root@10.0.0.2"));
    assertFalse(seen.isEmpty());
  }

  private static ChaosConfig multiHostConfig(String... hosts) {
    ChaosConfig config = new ChaosConfig();
    config.setMode("chaosblade");
    config.setTargetSelection("random");
    config.setScenario("kill-process");
    config.setSshUser("root");
    List<ChaosBladeTarget> targets = new ArrayList<ChaosBladeTarget>();
    for (String host : hosts) {
      ChaosBladeTarget t = new ChaosBladeTarget();
      t.setBladeTarget("remote");
      t.setTargetHost(host);
      t.setSshUser("root");
      // Skip live PID probe / SSH during unit tests.
      t.setInjectCommand("systemctl stop noop");
      targets.add(t);
    }
    config.setBladeTargets(targets);
    return config;
  }
}
