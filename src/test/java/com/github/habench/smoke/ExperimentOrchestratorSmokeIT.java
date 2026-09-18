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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;

import com.github.habench.bench.util.DriverMetricsBridge;
import com.github.habench.control.config.ExperimentYamlLoader;
import com.github.habench.control.experiment.ConnectionEndpoint;
import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.control.experiment.ExperimentPhase;
import com.github.habench.control.orchestrator.ExperimentOrchestrator;
import com.github.habench.control.orchestrator.ExperimentRun;

/**
 * L1 integration smoke: YAML → Orchestrator → real JDBC → noop chaos → COMPLETED.
 *
 * <p>Drivers covered: Sysbench, TPC-C (1 WH bootstrap), TSBS ({@code postgresql} target).
 *
 * <p>JDBC source (first match):
 * <ol>
 *   <li>{@code SMOKE_JDBC_URL} (+ optional {@code SMOKE_JDBC_USER}/{@code SMOKE_JDBC_PASSWORD})</li>
 *   <li>Testcontainers PostgreSQL (requires Docker; API ≥ 1.44 for Engine 25+)</li>
 * </ol>
 *
 * <p>Enable with {@code mvn -Psmoke verify} or {@code ./scripts/smoke-experiment.sh}.
 */
class ExperimentOrchestratorSmokeIT {

  static {
    // Docker Engine 25+/29 rejects docker-java's default API 1.32.
    if (System.getProperty("api.version") == null || System.getProperty("api.version").isEmpty()) {
      System.setProperty("api.version", "1.44");
    }
  }

  @TempDir
  Path runDir;

  private String previousRunDir;
  private String previousExternalUi;

  @BeforeAll
  static void requireJdbcSource() {
    if (hasExternalJdbc()) {
      return;
    }
    assumeTrue(DockerClientFactory.instance().isDockerAvailable(),
        "No SMOKE_JDBC_URL and Docker unavailable — skip integration smoke");
  }

  @BeforeEach
  void setUp() {
    previousRunDir = System.getProperty("habench.run.dir");
    previousExternalUi = System.getProperty("habench.externalUi");
    System.setProperty("habench.run.dir", runDir.toAbsolutePath().toString());
    System.setProperty("habench.externalUi", "true");
  }

  @AfterEach
  void tearDown() {
    if (previousRunDir != null) {
      System.setProperty("habench.run.dir", previousRunDir);
    } else {
      System.clearProperty("habench.run.dir");
    }
    if (previousExternalUi != null) {
      System.setProperty("habench.externalUi", previousExternalUi);
    } else {
      System.clearProperty("habench.externalUi");
    }
  }

  @Test
  void sysbenchNoopChaosCompletesAgainstPostgres() throws Exception {
    runAgainstJdbc("experiment-sysbench-noop-smoke.yaml", config -> { }, null);
  }

  @Test
  void tpccNoopChaosCompletesAgainstPostgres() throws Exception {
    runAgainstJdbc("experiment-tpcc-noop-smoke.yaml", config -> {
      try {
        ConnectionEndpoint ep = config.getConnections().get(0);
        Path props = TpccSmokeBootstrap.writeProps(runDir, ep);
        config.getDriver().setPropertiesFile(props.getFileName().toString());
        config.getDriver().setPrepareSchema(true);
      } catch (Exception e) {
        throw new IllegalStateException("TPC-C smoke props failed: " + e.getMessage(), e);
      }
    }, run -> {
      Map<String, Object> snap = DriverMetricsBridge.snapshot(run.getConfig());
      Object total = snap.get("total_transactions");
      long totalTx = total instanceof Number ? ((Number) total).longValue() : 0L;
      assertTrue(totalTx > 0,
          "TPC-C smoke should execute transactions, snapshot=" + snap);
    });
  }

  @Test
  void sysbenchAccountingHaCompletesAgainstPostgres() throws Exception {
    runAgainstJdbc("experiment-sysbench-accounting-smoke.yaml", config -> { }, run -> {
      assertNotNull(run.getBaselineSnapshot());
      assertNotNull(run.getPostSnapshot());
      assertTrue(run.getVerifyResult().isPassed(), run.getVerifyResult().getMessage());
    });
  }

  @Test
  void tsbsNoopChaosCompletesAgainstPostgres() throws Exception {
    runAgainstJdbc("experiment-tsbs-noop-smoke.yaml", config -> {
      if (config.getDriver().getTsbs() != null) {
        ConnectionEndpoint ep = config.getConnections().get(0);
        config.getDriver().getTsbs().setUser(ep.getUser());
        config.getDriver().getTsbs().setPassword(ep.getPassword() != null ? ep.getPassword() : "");
      }
    }, null);
  }

  private void runAgainstJdbc(String yamlName, Consumer<ExperimentConfig> customize,
      Consumer<ExperimentRun> afterAssert) throws Exception {
    if (hasExternalJdbc()) {
      ExperimentConfig config = loadSmokeConfig(yamlName);
      applyExternalJdbc(config);
      customize.accept(config);
      ExperimentRun run = new ExperimentOrchestrator().run(config);
      assertCompleted(run);
      if (afterAssert != null) {
        afterAssert.accept(run);
      }
      return;
    }

    try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
        .withDatabaseName("habench")
        .withUsername("test")
        .withPassword("test")) {
      postgres.start();
      ExperimentConfig config = loadSmokeConfig(yamlName);
      applyPostgres(config, postgres);
      customize.accept(config);
      ExperimentRun run = new ExperimentOrchestrator().run(config);
      assertCompleted(run);
      if (afterAssert != null) {
        afterAssert.accept(run);
      }
    }
  }

  private static void assertCompleted(ExperimentRun run) {
    assertEquals(ExperimentPhase.COMPLETED, run.getPhase(),
        () -> "expected COMPLETED, got " + run.getPhase() + " reason=" + run.getFailureReason());
    assertNull(run.getFailureReason());
    assertNotNull(run.getVerifyResult());
    assertTrue(run.getVerifyResult().isPassed(), run.getVerifyResult().getMessage());
    assertTrue(run.getTimeline().stream()
            .anyMatch(e -> e.getPhase() == ExperimentPhase.FAULT_INJECTING),
        "noop chaos should record FAULT_INJECTING");
    assertTrue(run.getFaultInjectTs() > 0);
    assertTrue(run.getFaultRecoverTs() >= run.getFaultInjectTs());
  }

  private static boolean hasExternalJdbc() {
    String url = System.getenv("SMOKE_JDBC_URL");
    return url != null && !url.trim().isEmpty();
  }

  private static ExperimentConfig loadSmokeConfig(String yamlName) throws Exception {
    Path path = Paths.get("src/test/resources/smoke/" + yamlName);
    if (!Files.isRegularFile(path)) {
      path = Paths.get("target/test-classes/smoke/" + yamlName);
    }
    assertTrue(Files.isRegularFile(path), "missing smoke YAML at " + path.toAbsolutePath());
    return ExperimentYamlLoader.load(path.toAbsolutePath().toString());
  }

  private static void applyExternalJdbc(ExperimentConfig config) {
    ConnectionEndpoint ep = config.getConnections().get(0);
    ep.setUrl(System.getenv("SMOKE_JDBC_URL").trim());
    String user = System.getenv("SMOKE_JDBC_USER");
    String password = System.getenv("SMOKE_JDBC_PASSWORD");
    if (user != null && !user.isEmpty()) {
      ep.setUser(user);
    }
    if (password != null) {
      ep.setPassword(password);
    }
    ep.setDriver("org.postgresql.Driver");
  }

  private static void applyPostgres(ExperimentConfig config, PostgreSQLContainer<?> postgres) {
    ConnectionEndpoint ep = config.getConnections().get(0);
    ep.setUrl(postgres.getJdbcUrl());
    ep.setUser(postgres.getUsername());
    ep.setPassword(postgres.getPassword());
    ep.setDriver("org.postgresql.Driver");
  }
}
