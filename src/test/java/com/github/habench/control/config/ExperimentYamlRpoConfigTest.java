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

package com.github.habench.control.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.control.ha.InsertHaExperimentSupport;
import com.github.habench.control.verify.FaultRpoSample;

/**
 * CI-gate coverage: YAML binds {@code rpoWindow}/{@code rpoSettleSec}, and per-fault
 * aggregate helpers stay consistent (no live DB).
 */
class ExperimentYamlRpoConfigTest {

  @TempDir
  Path tmp;

  @Test
  void loadsPerFaultRpoWindowAndSettleSecFromYaml() throws Exception {
    Path yaml = tmp.resolve("rpo-gate.yaml");
    Files.write(yaml, ("experiment:\n"
        + "  name: rpo-gate\n"
        + "  driver:\n"
        + "    type: sysbench\n"
        + "    sysbench:\n"
        + "      tables: 1\n"
        + "      tableSize: 10\n"
        + "      threads: 1\n"
        + "      mix:\n"
        + "        insert: 100\n"
        + "  phases:\n"
        + "    loadDurationSec: 60\n"
        + "    warmingUpSec: 5\n"
        + "    rpoSettleSec: 20\n"
        + "  verify:\n"
        + "    enabled: true\n"
        + "    accountingHa: true\n"
        + "    rpoWindow: per-fault\n"
        + "    maxRowDelta: 2\n"
        + "  snapshot:\n"
        + "    enabled: true\n"
        + "    tables: [sbtest1]\n"
        + "  chaos:\n"
        + "    enabled: false\n"
        + "    mode: noop\n"
        + "  connections:\n"
        + "    - name: n1\n"
        + "      url: jdbc:postgresql://127.0.0.1:5432/postgres\n"
        + "      driver: org.postgresql.Driver\n"
        + "      user: postgres\n"
        + "      password: postgres\n").getBytes(StandardCharsets.UTF_8));

    ExperimentConfig config = ExperimentYamlLoader.load(yaml.toString());
    assertEquals(20, config.getPhases().getRpoSettleSec());
    assertEquals("per-fault", config.getVerify().getRpoWindow());
    assertTrue(config.getVerify().isPerFaultRpoWindow());
    assertTrue(InsertHaExperimentSupport.isPerFaultRpoWindow(config));
  }

  @Test
  void fullRpoWindowDisablesPerFaultFlag() throws Exception {
    Path yaml = tmp.resolve("rpo-full.yaml");
    Files.write(yaml, ("experiment:\n"
        + "  name: rpo-full\n"
        + "  driver:\n"
        + "    type: sysbench\n"
        + "  phases:\n"
        + "    loadDurationSec: 30\n"
        + "  verify:\n"
        + "    enabled: true\n"
        + "    rpoWindow: full\n"
        + "  connections:\n"
        + "    - name: n1\n"
        + "      url: jdbc:postgresql://127.0.0.1:5432/postgres\n"
        + "      driver: org.postgresql.Driver\n"
        + "      user: u\n"
        + "      password: p\n").getBytes(StandardCharsets.UTF_8));

    ExperimentConfig config = ExperimentYamlLoader.load(yaml.toString());
    assertFalse(config.getVerify().isPerFaultRpoWindow());
    assertFalse(InsertHaExperimentSupport.isPerFaultRpoWindow(config));
  }

  @Test
  void defaultVerifyConfigIsPerFaultWindow() {
    ExperimentConfig config = new ExperimentConfig();
    assertTrue(config.getVerify().isPerFaultRpoWindow());
    assertEquals(15, config.getPhases().getRpoSettleSec());
  }

  @Test
  void worstMissingAndSumAccountedHelpers() {
    java.util.List<FaultRpoSample> samples = java.util.Arrays.asList(
        new FaultRpoSample(1, 10, 20, 10, 0, 0),
        new FaultRpoSample(2, 10, 15, 10, 5, 5),
        new FaultRpoSample(3, 10, 18, 10, 2, 2));
    assertEquals(5L, InsertHaExperimentSupport.worstMissing(samples));
    assertEquals(30L, InsertHaExperimentSupport.sumAccounted(samples));
  }
}
