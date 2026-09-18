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
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.github.habench.bench.tsbs.TsbsAccounting;
import com.github.habench.bench.tsbs.TsbsTarget;
import com.github.habench.bench.tsbs.load.KaiwudbLoader;
import com.github.habench.bench.tsbs.load.TdengineLoader;
import com.github.habench.bench.tsbs.load.TsbsLoader;
import com.github.habench.bench.tsbs.load.TsbsLoaders;
import com.github.habench.bench.util.JdbcConnectionResolver;
import com.github.habench.bench.util.JdbcEndpointManager;
import com.github.habench.control.experiment.ConnectionEndpoint;
import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.control.experiment.TsbsConfig;
import com.github.habench.control.ha.InsertHaExperimentSupport;

/**
 * L0 TSBS connection/config smoke for KaiwuDB and TDengine.
 *
 * <p>Validates YAML load, target/loader wiring, JDBC URL/driver, accounting table keys, and
 * insert-HA activation. Does not require a live KaiwuDB or TDengine cluster.
 *
 * <p>Run with default {@code mvn test} or {@code ./scripts/smoke-experiment.sh --l0-only}.
 */
class TsbsVendorSmokeTest {

  static Stream<Arguments> vendorFixtures() {
    return Stream.of(
        Arguments.of(
            "kaiwudb",
            "/fixtures/tsbs/experiment-tsbs-kaiwudb-smoke.yaml",
            TsbsTarget.KAIWUDB2_0,
            KaiwudbLoader.class,
            "props.cluster.local",
            "multi-host",
            "org.postgresql.Driver",
            "jdbc:postgresql:",
            "tsbs_benchmark.cpu",
            true),
        Arguments.of(
            "tdengine",
            "/fixtures/tsbs/experiment-tsbs-tdengine-smoke.yaml",
            TsbsTarget.TDENGINE,
            TdengineLoader.class,
            "props.tdengine.local",
            "failover",
            "com.taosdata.jdbc.ws.WebSocketDriver",
            "jdbc:TAOS-WS:",
            "cpu",
            false));
  }

  @ParameterizedTest(name = "tsbs smoke: {0}")
  @MethodSource("vendorFixtures")
  @DisplayName("TSBS vendor fixture loads and wires loader/JDBC correctly")
  void vendorTsbsFixtureIsConsistent(
      String vendor,
      String resourcePath,
      TsbsTarget expectedTarget,
      Class<? extends TsbsLoader> expectedLoader,
      String propertiesFile,
      String connectionStrategy,
      String jdbcDriver,
      String jdbcUrlPrefix,
      String accountingTable,
      boolean multiHost) throws Exception {
    ExperimentConfig config = loadFixture(resourcePath);

    assertEquals("tsbs", config.getDriver().getType(), vendor + " driver.type");
    assertEquals(propertiesFile, config.getDriver().getPropertiesFile(),
        vendor + " propertiesFile");
    assertEquals(connectionStrategy, config.getConnectionStrategy(),
        vendor + " connectionStrategy");

    TsbsConfig tsbs = config.getDriver().getTsbs();
    assertNotNull(tsbs, vendor + " tsbs block");
    assertEquals(expectedTarget, TsbsTarget.parse(tsbs.getTarget()), vendor + " target");
    assertEquals("cpu-only", tsbs.getUseCase());
    assertTrue(tsbs.getColumns() > 0 && tsbs.getColumns() % 10 == 0, vendor + " columns");
    assertTrue(tsbs.isGenerateData(), vendor + " generateData");
    assertTrue(tsbs.isDoCreateDb(), vendor + " doCreateDb");
    assertFalse(tsbs.isRunQueries(), vendor + " write smoke keeps runQueries=false");
    assertTrue(tsbs.getScale() > 0);
    assertTrue(tsbs.getWorkers() > 0);
    assertTrue(tsbs.getBatchSize() > 0);

    TsbsLoader loader = TsbsLoaders.resolve(tsbs);
    assertTrue(expectedLoader.isInstance(loader),
        vendor + " loader class expected " + expectedLoader.getSimpleName()
            + " but was " + loader.getClass().getSimpleName());

    assertEquals(accountingTable, TsbsAccounting.primaryTable(tsbs),
        vendor + " accounting primary table");
    assertTrue(config.getSnapshot().isEnabled(), vendor + " snapshot.enabled");
    assertTrue(config.getSnapshot().getTables().contains(accountingTable),
        vendor + " snapshot tables should include " + accountingTable);
    assertTrue(config.getVerify().isEnabled(), vendor + " verify.enabled");
    assertTrue(config.getVerify().isAccountingHa(), vendor + " accountingHa");
    assertEquals(2, config.getVerify().getMaxRowDelta(), vendor + " maxRowDelta");
    assertTrue(InsertHaExperimentSupport.isActive(config),
        vendor + " InsertHaExperimentSupport should be active");
    assertTrue(InsertHaExperimentSupport.isWriteBurstDriver(config),
        vendor + " TSBS is write-burst for accounting window");

    assertJdbc(vendor, config, jdbcDriver, jdbcUrlPrefix, multiHost);
    assertNotNull(config.getChaos());
    assertTrue(config.getChaos().isEnabled());
    assertEquals("noop", config.getChaos().getMode(),
        vendor + " L0 fixture uses noop chaos (no live blade)");
  }

  private static void assertJdbc(String vendor, ExperimentConfig config, String jdbcDriver,
      String jdbcUrlPrefix, boolean multiHost) throws Exception {
    List<ConnectionEndpoint> connections = config.getConnections();
    assertNotNull(connections);
    assertFalse(connections.isEmpty(), vendor + " connections");
    for (ConnectionEndpoint c : connections) {
      assertNotNull(c.getUrl());
      assertTrue(c.getUrl().regionMatches(true, 0, jdbcUrlPrefix, 0, jdbcUrlPrefix.length()),
          vendor + " JDBC URL should start with " + jdbcUrlPrefix + " but was " + c.getUrl());
      assertEquals(jdbcDriver, c.getDriver(), vendor + " JDBC driver");
    }

    JdbcEndpointManager mgr = JdbcConnectionResolver.resolveManager(config);
    assertNotNull(mgr);
    if (multiHost) {
      assertTrue(mgr.isDriverMultiHost(), vendor + " should resolve MULTI_HOST");
      assertEquals(1, mgr.getEndpoints().size());
    } else {
      assertFalse(mgr.isDriverMultiHost(), vendor + " should use discrete/failover endpoints");
      assertEquals(JdbcEndpointManager.Strategy.FAILOVER, mgr.getStrategy());
    }
  }

  private static ExperimentConfig loadFixture(String resourcePath) throws Exception {
    URL url = TsbsVendorSmokeTest.class.getResource(resourcePath);
    assertNotNull(url, "missing classpath resource " + resourcePath);
    Path path = Paths.get(url.toURI());
    return ExperimentYamlLoader.load(path.toString());
  }
}
