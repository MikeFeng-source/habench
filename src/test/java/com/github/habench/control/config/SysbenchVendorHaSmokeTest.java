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

import java.net.URL;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.github.habench.bench.sysbench.SysbenchMixHelper;
import com.github.habench.bench.util.JdbcConnectionResolver;
import com.github.habench.bench.util.JdbcEndpointManager;
import com.github.habench.control.chaos.ChaosBladeInjectionJob;
import com.github.habench.control.chaos.ChaosBladePlanResolver;
import com.github.habench.control.experiment.ChaosBladeTarget;
import com.github.habench.control.experiment.ChaosConfig;
import com.github.habench.control.experiment.ConnectionEndpoint;
import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.control.ha.InsertHaExperimentSupport;

/**
 * L0 Sysbench+HA smoke for OceanBase / TiDB / KaiwuDB vendor shapes.
 *
 * <p>Validates YAML load, insert-only accounting HA, ChaosBlade plan resolution (no SSH/PID —
 * fixtures set {@code injectCommand}), and JDBC endpoint strategy. Does not require a live cluster.
 *
 * <p>Run with default {@code mvn test}.
 */
class SysbenchVendorHaSmokeTest {

  static Stream<Arguments> vendorFixtures() {
    return Stream.of(
        Arguments.of(
            "oceanbase",
            "/fixtures/sysbench-ha/experiment-sysbench-oceanbase-ha-smoke.yaml",
            "props.oceanbase.local",
            "observer",
            "round-robin",
            "com.mysql.cj.jdbc.Driver",
            "jdbc:mysql:",
            false),
        Arguments.of(
            "tidb",
            "/fixtures/sysbench-ha/experiment-sysbench-tidb-ha-smoke.yaml",
            "props.tidb.local",
            "tidb-server",
            "round-robin",
            "com.mysql.cj.jdbc.Driver",
            "jdbc:mysql:",
            false),
        Arguments.of(
            "kaiwudb",
            "/fixtures/sysbench-ha/experiment-sysbench-kaiwudb-ha-smoke.yaml",
            "props.cluster.local",
            "kwbase",
            "multi-host",
            "org.postgresql.Driver",
            "jdbc:postgresql:",
            true));
  }

  @ParameterizedTest(name = "sysbench HA smoke: {0}")
  @MethodSource("vendorFixtures")
  @DisplayName("Sysbench+HA vendor fixture loads and plans correctly")
  void vendorSysbenchHaFixtureIsConsistent(
      String vendor,
      String resourcePath,
      String propertiesFile,
      String processName,
      String connectionStrategy,
      String jdbcDriver,
      String jdbcUrlPrefix,
      boolean multiHost) throws Exception {
    ExperimentConfig config = loadFixture(resourcePath);

    assertCommonSysbenchHaShape(vendor, config);
    assertEquals(propertiesFile, config.getDriver().getPropertiesFile(),
        vendor + " propertiesFile");
    assertEquals(connectionStrategy, config.getConnectionStrategy(),
        vendor + " connectionStrategy");

    assertChaosBladeTargets(vendor, config.getChaos(), processName);
    assertJdbcEndpoints(vendor, config, jdbcDriver, jdbcUrlPrefix, multiHost);
    assertChaosPlanResolvesWithoutLiveProbe(vendor, config.getChaos());
  }

  private static void assertCommonSysbenchHaShape(String vendor, ExperimentConfig config) {
    assertNotNull(config.getName(), vendor + " name");
    assertTrue(config.getName().toLowerCase().contains("sysbench"),
        vendor + " name should mention sysbench");
    assertEquals("sysbench", config.getDriver().getType());
    assertNotNull(config.getDriver().getSysbench());
    assertTrue(SysbenchMixHelper.isInsertOnly(config.getDriver().getSysbench()),
        vendor + " must be insert-only for accounting HA");
    assertTrue(config.getSnapshot().isEnabled(), vendor + " snapshot.enabled");
    assertNotNull(config.getSnapshot().getTables());
    assertEquals(4, config.getSnapshot().getTables().size(), vendor + " snapshot tables");
    for (int i = 1; i <= 4; i++) {
      assertTrue(config.getSnapshot().getTables().contains("sbtest" + i),
          vendor + " missing sbtest" + i);
    }
    assertTrue(config.getVerify().isEnabled(), vendor + " verify.enabled");
    assertTrue(config.getVerify().isAccountingHa(), vendor + " verify.accountingHa");
    assertEquals(2, config.getVerify().getMaxRowDelta(), vendor + " maxRowDelta");
    assertTrue(config.getVerify().isPerFaultRpoWindow(),
        vendor + " verify.rpoWindow should be per-fault (default HA RPO)");
    assertTrue(config.getPhases().getRpoSettleSec() > 0, vendor + " phases.rpoSettleSec");
    assertTrue(InsertHaExperimentSupport.isActive(config),
        vendor + " InsertHaExperimentSupport should be active");
    assertTrue(InsertHaExperimentSupport.isPerFaultRpoWindow(config),
        vendor + " InsertHaExperimentSupport.isPerFaultRpoWindow");
    assertFalse(InsertHaExperimentSupport.isWriteBurstDriver(config),
        vendor + " sysbench is continuous insert, not write-burst");

    assertNotNull(config.getPhases());
    assertTrue(config.getPhases().getLoadDurationSec() > 0
            || config.getPhases().getSteadySec() > 0,
        vendor + " needs loadDurationSec or steadySec");
    assertTrue(config.getPhases().getRecoveryTimeoutSec() > 0);
    assertTrue(config.getPhases().getDegradeDetectTimeoutSec() > 0);

    ChaosConfig chaos = config.getChaos();
    assertNotNull(chaos);
    assertTrue(chaos.isEnabled());
    assertEquals("chaosblade", chaos.getMode());
    assertEquals("kill-db-process", chaos.getScenario());
    assertEquals("random", chaos.getTargetSelection());
    assertTrue(chaos.getCycleIntervalSec() > 0);
    assertTrue(chaos.resolveRecoverVerifyTimeoutSec() >= 120,
        vendor + " recoverVerifyTimeoutSec");
  }

  private static void assertChaosBladeTargets(String vendor, ChaosConfig chaos, String processName) {
    List<ChaosBladeTarget> targets = chaos.getBladeTargets();
    assertNotNull(targets);
    assertEquals(3, targets.size(), vendor + " bladeTargets count");
    Set<String> hosts = new HashSet<String>();
    for (ChaosBladeTarget t : targets) {
      assertEquals("remote", t.getBladeTarget(), vendor + " bladeTarget");
      assertNotNull(t.getTargetHost());
      assertFalse(t.getTargetHost().trim().isEmpty());
      hosts.add(t.getTargetHost().trim());
      assertEquals(processName, t.getProcessName(), vendor + " processName");
      assertNotNull(t.getInjectCommand());
      assertFalse(t.getInjectCommand().trim().isEmpty(),
          vendor + " injectCommand required (offline plan / skip PID probe)");
      assertNotNull(t.getRecoverCommand());
      assertFalse(t.getRecoverCommand().trim().isEmpty(), vendor + " recoverCommand");
    }
    assertEquals(3, hosts.size(), vendor + " distinct blade hosts");
  }

  private static void assertJdbcEndpoints(String vendor, ExperimentConfig config, String jdbcDriver,
      String jdbcUrlPrefix, boolean multiHost) throws Exception {
    List<ConnectionEndpoint> connections = config.getConnections();
    assertNotNull(connections);
    assertFalse(connections.isEmpty());
    for (ConnectionEndpoint c : connections) {
      assertNotNull(c.getUrl());
      assertTrue(c.getUrl().startsWith(jdbcUrlPrefix),
          vendor + " JDBC URL should start with " + jdbcUrlPrefix + " but was " + c.getUrl());
      assertEquals(jdbcDriver, c.getDriver());
    }

    JdbcEndpointManager mgr = JdbcConnectionResolver.resolveManager(config);
    assertNotNull(mgr);
    if (multiHost) {
      assertTrue(mgr.isDriverMultiHost(), vendor + " should resolve to MULTI_HOST manager");
      assertEquals(1, mgr.getEndpoints().size());
      assertTrue(JdbcEndpointManager.Strategy.MULTI_HOST == mgr.getStrategy()
              || mgr.getEndpoints().get(0).getUrl().contains(","),
          vendor + " multi-host URL expected");
    } else {
      assertFalse(mgr.isDriverMultiHost(), vendor + " should use discrete endpoints");
      assertEquals(3, mgr.getEndpoints().size(), vendor + " discrete endpoints");
      assertEquals(JdbcEndpointManager.Strategy.ROUND_ROBIN, mgr.getStrategy());
    }
  }

  private static void assertChaosPlanResolvesWithoutLiveProbe(String vendor, ChaosConfig chaos)
      throws Exception {
    List<ChaosBladeInjectionJob> all = ChaosBladePlanResolver.resolveAllJobs(chaos);
    ChaosBladePlanResolver.validateJobs(all);
    assertEquals(3, all.size(), vendor + " resolveAllJobs size");
    for (ChaosBladeInjectionJob job : all) {
      assertTrue(job.hasInjectCommand(), vendor + " job injectCommand");
      assertNotNull(job.getEndpoint().getTargetHost());
    }

    Set<String> avoid = new HashSet<String>(Arrays.asList(
        all.get(0).getEndpoint().label(),
        all.get(1).getEndpoint().label()));
    List<ChaosBladeInjectionJob> picked = ChaosBladePlanResolver.resolveJobs(chaos, avoid);
    assertEquals(1, picked.size(), vendor + " random pick size");
    assertEquals(all.get(2).getEndpoint().label(), picked.get(0).getEndpoint().label(),
        vendor + " random pick should prefer the unused host");
  }

  private static ExperimentConfig loadFixture(String resourcePath) throws Exception {
    URL url = SysbenchVendorHaSmokeTest.class.getResource(resourcePath);
    assertNotNull(url, "missing classpath resource " + resourcePath);
    Path path = Paths.get(url.toURI());
    return ExperimentYamlLoader.load(path.toString());
  }
}
