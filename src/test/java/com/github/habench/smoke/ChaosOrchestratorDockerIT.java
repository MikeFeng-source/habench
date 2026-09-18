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

package com.github.habench.smoke;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

import com.github.habench.control.chaos.ChaosInjectionResult;
import com.github.habench.control.chaos.ChaosOrchestrator;
import com.github.habench.control.experiment.ChaosConfig;

/**
 * L2 chaos smoke: real Docker stop/start against a throwaway container.
 *
 * <p>Enable with {@code -Psmoke}. Skips when Docker is unavailable.
 * ChaosBlade remains manual ({@code SMOKE_CHAOSBLADE} profile experiments).
 */
class ChaosOrchestratorDockerIT {

  static {
    if (System.getProperty("api.version") == null || System.getProperty("api.version").isEmpty()) {
      System.setProperty("api.version", "1.44");
    }
  }

  @BeforeAll
  static void requireDocker() {
    assumeTrue(DockerClientFactory.instance().isDockerAvailable(),
        "Docker unavailable — skip L2 docker chaos IT");
  }

  @Test
  void dockerStopAndRecoverContainer() throws Exception {
    try (GenericContainer<?> victim = new GenericContainer<>(DockerImageName.parse("alpine:3.20"))
        .withCommand("sleep", "3600")) {
      victim.start();
      String name = victim.getContainerName().replaceFirst("^/", "");

      ChaosConfig chaos = new ChaosConfig();
      chaos.setEnabled(true);
      chaos.setMode("docker");
      chaos.setScenario("docker-stop-container");
      chaos.setTargetContainer(name);
      chaos.setAutoDestroy(true);
      chaos.setAutoRecoverContainer(true);

      ChaosOrchestrator orch = new ChaosOrchestrator();
      ChaosInjectionResult inject = orch.inject(chaos);
      assertTrue(inject.isSuccess(), inject.getMessage());
      orch.destroy(chaos, inject);
    }
  }
}
