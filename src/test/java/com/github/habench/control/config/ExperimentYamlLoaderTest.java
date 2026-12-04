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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.Test;

import com.github.habench.bench.DriverRegistry;
import com.github.habench.bench.jmeter.JMeterScenes;
import com.github.habench.control.experiment.ExperimentConfig;

class ExperimentYamlLoaderTest {

  @Test
  void loadsTpccHaExampleProfile() throws Exception {
    Path path = Paths.get("src/main/resources/profiles/experiment-tpcc-ha.example.yaml");
    ExperimentConfig config = ExperimentYamlLoader.load(path.toString());

    assertEquals("tpcc-ha-noop", config.getName());
    assertEquals("tpcc", config.getDriver().getType());
    assertTrue(config.getChaos().isEnabled());
    assertEquals("noop", config.getChaos().getMode());
    assertNotNull(config.getPhases());
    assertNotNull(config.getVerify());
    assertTrue(config.getConnections().size() >= 1);
  }

  @Test
  void loadsSysbenchHaExampleProfile() throws Exception {
    Path path = Paths.get("src/main/resources/profiles/experiment-sysbench-ha.example.yaml");
    ExperimentConfig config = ExperimentYamlLoader.load(path.toString());

    assertEquals("sysbench-ha", config.getName());
    assertEquals("sysbench", config.getDriver().getType());
    assertNotNull(config.getDriver().getSysbench());
    assertTrue(config.getDriver().getSysbench().getThreads() > 0);
  }

  @Test
  void loadsJmeterShigLocalExampleProfile() throws Exception {
    Path path = Paths.get("src/main/resources/profiles/experiment-jmeter-shig-local.example.yaml");
    ExperimentConfig config = ExperimentYamlLoader.load(path.toString());

    assertEquals("jmeter-shig-local", config.getName());
    assertEquals("shig", config.getDriver().getType());
    assertEquals("kaiwudb", config.getDatabaseId());
    assertNotNull(config.getDriver().getJmeter());
    assertTrue(config.getDriver().getJmeter().isRunSetup());
    assertFalse(config.getChaos().isEnabled());
    assertFalse(config.getPhases().isQuiesceBeforeFault());
    assertNotNull(DriverRegistry.resolve("shig"));
    assertEquals("shig", DriverRegistry.resolve("shig").id());
  }

  @Test
  void loadsJmeterShigHaExampleProfile() throws Exception {
    Path path = Paths.get(
        "src/main/resources/profiles/vendor/experiment-jmeter-shig-chaosblade-ha.example.yaml");
    ExperimentConfig config = ExperimentYamlLoader.load(path.toString());

    assertEquals("shig", config.getDriver().getType());
    assertTrue(config.getChaos().isEnabled());
    assertEquals("chaosblade", config.getChaos().getMode());
    assertFalse(config.getPhases().isQuiesceBeforeFault());
    for (String scene : JMeterScenes.all()) {
      assertNotNull(DriverRegistry.resolve(scene), scene);
    }
  }
}
