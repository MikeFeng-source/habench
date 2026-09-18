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

package com.github.habench.control.capability;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DbCapabilityRegistryTest {

  private DbCapabilityRegistry registry;

  @BeforeEach
  void setUp() throws Exception {
    Path path = Paths.get("config/db-capabilities.yaml");
    try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
      registry = DbCapabilityRegistry.parse(reader);
    }
  }

  @Test
  void rejectsStandaloneHa() {
    List<String> failures =
        registry.validateExperiment("postgresql", "sysbench", true, false);
    assertFalse(failures.isEmpty());
    assertTrue(failures.get(0).contains("HA-eligible") || failures.get(0).contains("distributed"));
  }

  @Test
  void rejectsRelationalTsbsFormal() {
    List<String> failures = registry.validateExperiment("tidb", "tsbs", false, false);
    assertFalse(failures.isEmpty());
  }

  @Test
  void rejectsTimeseriesSysbench() {
    List<String> failures =
        registry.validateExperiment("tdengine", "sysbench", false, false);
    assertFalse(failures.isEmpty());
  }

  @Test
  void allowsDistributedHa() {
    List<String> failures =
        registry.validateExperiment("kaiwudb", "sysbench", true, false);
    assertTrue(failures.isEmpty(), failures.toString());
  }

  @Test
  void kaiwudbDataPathsHintPreservesCase() {
    var cap = registry.get("kaiwudb");
    assertFalse(cap.getDataPathsHint().isEmpty());
    assertTrue(cap.getDataPathsHint().get(0).startsWith("/data/"));
    assertFalse(cap.getCompressionAlgorithms().isEmpty());
  }

  @Test
  void allowsTimeseriesTsbs() {
    List<String> failures =
        registry.validateExperiment("tdengine", "tsbs", false, false);
    assertTrue(failures.isEmpty(), failures.toString());
  }

  @Test
  void transactionGoalRelationalOnly() {
    assertTrue(registry.validateTransactionGoal("kaiwudb").isEmpty());
    assertFalse(registry.validateTransactionGoal("tdengine").isEmpty());
  }

  @Test
  void allowImplTsbsForPostgresSmoke() {
    List<String> blocked =
        registry.validateExperiment("postgresql", "tsbs", false, false);
    assertFalse(blocked.isEmpty());
    List<String> allowed =
        registry.validateExperiment("postgresql", "tsbs", false, true);
    assertTrue(allowed.isEmpty(), allowed.toString());
  }
}
