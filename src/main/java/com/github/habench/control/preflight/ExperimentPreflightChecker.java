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

package com.github.habench.control.preflight;

import java.io.File;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.bench.util.JdbcConnectionInfo;
import com.github.habench.bench.util.JdbcConnectionResolver;
import com.github.habench.bench.util.JdbcEndpointManager;
import com.github.habench.bench.tsbs.load.InfluxSqlExecutor;
import com.github.habench.control.chaos.ChaosBladeEndpoint;
import com.github.habench.control.chaos.ChaosBladeInjectionJob;
import com.github.habench.control.chaos.ChaosBladePathResolver;
import com.github.habench.control.chaos.ChaosBladePlanResolver;
import com.github.habench.control.chaos.ChaosBladeRunner;
import com.github.habench.control.experiment.ChaosBladeTarget;
import com.github.habench.control.chaos.ChaosScenarioCatalog;
import com.github.habench.control.chaos.ChaosSshExecutor;
import com.github.habench.bench.jmeter.JMeterPaths;
import com.github.habench.bench.jmeter.JMeterScenes;
import com.github.habench.bench.tsbs.TsbsTarget;
import com.github.habench.bench.tpcc.TpccAccounting;
import com.github.habench.control.capability.DbCapabilityRegistry;
import com.github.habench.control.experiment.ChaosConfig;
import com.github.habench.control.ha.InsertHaExperimentSupport;
import com.github.habench.control.experiment.JmeterConfig;
import com.github.habench.control.experiment.TsbsConfig;
import com.github.habench.control.experiment.ConnectionEndpoint;
import com.github.habench.control.experiment.ExperimentConfig;

/**
 * Validates experiment dependencies before load starts: target processes, JDBC connectivity,
 * and ChaosBlade availability.
 */
public final class ExperimentPreflightChecker {
  private static final Logger log = LogManager.getLogger(ExperimentPreflightChecker.class);
  private static final int JDBC_VALIDATION_SEC = 5;

  private ExperimentPreflightChecker() {}

  public static void validate(ExperimentConfig config) throws ExperimentPreflightException {
    List<String> failures = new ArrayList<String>();
    ChaosConfig chaos = config.getChaos();

    collectCapabilityChecks(config, failures);

    if (chaos != null && chaos.isEnabled() && "chaosblade".equalsIgnoreCase(chaos.getMode())) {
      collectProcessChecks(chaos, failures);
    }

    collectDatabaseChecks(config, failures);

    if (chaos != null && chaos.isEnabled() && "chaosblade".equalsIgnoreCase(chaos.getMode())) {
      collectChaosBladeChecks(chaos, failures);
      collectChaosCycleChecks(chaos, failures);
    }

    if (config.getDriver() != null && "tsbs".equalsIgnoreCase(config.getDriver().getType())) {
      collectTsbsChecks(config, failures);
    }

    if (config.getDriver() != null && JMeterScenes.isJmeterScene(config.getDriver().getType())) {
      collectJmeterChecks(config, failures);
    }

    if (InsertHaExperimentSupport.isActive(config)) {
      collectInsertHaChecks(config, failures);
    }

    if (!failures.isEmpty()) {
      throw new ExperimentPreflightException(failures);
    }
    log.info("Experiment preflight passed for '{}'", config.getName());
  }

  private static void collectCapabilityChecks(ExperimentConfig config, List<String> failures) {
    String databaseId = config.getDatabaseId();
    if (databaseId == null || databaseId.trim().isEmpty()) {
      return;
    }
    try {
      DbCapabilityRegistry registry = DbCapabilityRegistry.get();
      boolean haEnabled = config.getChaos() != null && config.getChaos().isEnabled();
      String driverType =
          config.getDriver() != null ? config.getDriver().getType() : "";
      boolean allowImpl =
          Boolean.parseBoolean(
              System.getProperty("habench.allowImplTsbs", "false"));
      List<String> caps =
          registry.validateExperiment(databaseId, driverType, haEnabled, allowImpl);
      for (String msg : caps) {
        failures.add("[CAPABILITY] " + msg);
      }
    } catch (RuntimeException e) {
      failures.add("[CAPABILITY] failed to load db-capabilities: " + e.getMessage());
    }
  }

  private static void collectInsertHaChecks(ExperimentConfig config, List<String> failures) {
    if (config.getSnapshot() == null || config.getSnapshot().getTables() == null
        || config.getSnapshot().getTables().isEmpty()) {
      failures.add("[VERIFY] accounting HA requires snapshot.tables "
          + "(e.g. sbtest1..sbtest4, benchmark.cpu, or "
          + "bmsql_history/bmsql_oorder/bmsql_order_line for TPC-C)");
      return;
    }
    String driverType = config.getDriver() != null ? config.getDriver().getType() : "";
    if ("tpcc".equalsIgnoreCase(driverType)) {
      for (String table : config.getSnapshot().getTables()) {
        if (TpccAccounting.isUnsafeForAccounting(table)) {
          failures.add("[VERIFY] TPC-C accountingHa cannot use snapshot table '" + table
              + "' (row count not insert-monotonic). Use "
              + TpccAccounting.recommendedSnapshotTables()
              + " or disable accountingHa");
        }
      }
    }
  }

  private static void collectJmeterChecks(ExperimentConfig config, List<String> failures) {
    String scene = config.getDriver().getType();
    JmeterConfig jm = config.getDriver().getJmeter();
    if (jm == null) {
      jm = new JmeterConfig();
    }
    try {
      File home = JMeterPaths.resolveJmeterHome(jm);
      File bin = JMeterPaths.jmeterBin(home);
      if (!bin.isFile()) {
        failures.add("[JMETER] bin/jmeter not found under " + home.getAbsolutePath());
      }
    } catch (Exception e) {
      failures.add("[JMETER] " + e.getMessage());
    }
    File jmx = JMeterPaths.resolveJmx(jm, scene);
    if (!jmx.isFile()) {
      failures.add("[JMETER] plan.jmx missing: " + jmx.getAbsolutePath());
    }
    File seed = JMeterPaths.resolveSeedConfPath(jm);
    if (!seed.isDirectory()) {
      failures.add("[JMETER] seedConfPath missing: " + seed.getAbsolutePath());
    }
    File lib = JMeterPaths.resolveLibDir(jm);
    File sampler = new File(lib, "kaiwudb-svt-sampler-1.2.0-SNAPSHOT.jar");
    File jdbc = new File(lib, "kaiwudb-jdbc-2.1.0.jar");
    if (!sampler.isFile()) {
      failures.add("[JMETER] missing sampler jar: " + sampler.getAbsolutePath()
          + " (run third_party/kwjdbc-svt/scripts/sync-jars.sh)");
    }
    if (!jdbc.isFile()) {
      failures.add("[JMETER] missing JDBC jar: " + jdbc.getAbsolutePath()
          + " (run third_party/kwjdbc-svt/scripts/sync-jars.sh)");
    }
    if (!JMeterScenes.SGCC.equalsIgnoreCase(scene)) {
      File setup = JMeterPaths.resolveSetupScript(jm, scene);
      if (!setup.isFile()) {
        failures.add("[JMETER] setup.sh missing: " + setup.getAbsolutePath());
      }
    } else {
      String sample = jm.getSampleDataFile();
      if (sample == null || sample.trim().isEmpty() || !new File(sample.trim()).isFile()) {
        failures.add("[JMETER] sgcc requires driver.jmeter.sampleDataFile → data.csv "
            + "(user.write.sample_data); optional webapp on user.read.webapp_host:port");
      }
    }
    if (config.getConnections() == null || config.getConnections().isEmpty()) {
      failures.add("[JMETER] connections[0] required for user.db.url");
    }
  }

  private static void collectTsbsChecks(ExperimentConfig config, List<String> failures) {
    TsbsConfig tsbs = config.getDriver().getTsbs();
    try {
      TsbsTarget.parse(tsbs.getTarget());
    } catch (Exception e) {
      failures.add("[TSBS] " + e.getMessage());
      return;
    }
    String useCase = tsbs.getUseCase() != null ? tsbs.getUseCase().trim() : "";
    boolean shig = "shig".equalsIgnoreCase(useCase);
    if (!shig && !"cpu-only".equalsIgnoreCase(useCase)) {
      failures.add("[TSBS] Java TSBS driver supports use-case cpu-only and shig only");
    }
    if (shig) {
      try {
        TsbsTarget target = TsbsTarget.parse(tsbs.getTarget());
        if (target == TsbsTarget.POSTGRESQL) {
          failures.add("[TSBS] shig use-case supports kaiwudb, TDengine, influxdb, and iotdb");
        }
      } catch (Exception ignored) {
        // target parse failure already recorded above
      }
      if (tsbs.getColumns() != 10) {
        failures.add("[TSBS] shig use-case requires columns=10");
      }
      if (tsbs.isRunQueries()) {
        failures.add("[TSBS] shig use-case is write-oriented; set runQueries=false "
            + "(cpu-only query families do not apply to cnc/electmeter/tighten)");
      }
    }
    if (tsbs.isRunQueries() && !shig) {
      String qt = tsbs.getQueryType() != null ? tsbs.getQueryType().trim() : "";
      String qf = tsbs.getQueryFile() != null ? tsbs.getQueryFile().trim() : "";
      if (qt.isEmpty() && qf.isEmpty()) {
        failures.add("[TSBS] runQueries=true requires queryType "
            + "(e.g. count-all, single-groupby-1-1-1, double-groupby-1, lastpoint, "
            + "cpu-max-all-1, high-cpu-1, groupby-orderby-limit) or a non-empty queryFile");
      }
    }
    if (tsbs.getColumns() <= 0 || tsbs.getColumns() % 10 != 0) {
      failures.add("[TSBS] columns must be a positive multiple of 10");
    }
  }

  private static void collectProcessChecks(ChaosConfig chaos, List<String> failures) {
    try {
      List<ChaosBladeInjectionJob> jobs = ChaosBladePlanResolver.resolveAllJobs(chaos);
      ChaosBladePlanResolver.validateJobs(jobs);
      String scenario = chaos.getScenario() != null ? chaos.getScenario().trim().toLowerCase() : "";

      for (ChaosBladeInjectionJob job : jobs) {
        ChaosBladeEndpoint endpoint = job.getEndpoint();
        try {
          // Custom injectCommand (e.g. systemctl stop tidb+tikv) does not need a ChaosBlade PID.
          if (job.hasInjectCommand()) {
            String processName = endpoint.getProcessName();
            if (processName == null || processName.isEmpty()) {
              processName = chaos.getProcessName();
            }
            if (processName != null && !processName.isEmpty()) {
              ProcessExistenceChecker.requireProcessName(endpoint, processName);
            }
            continue;
          }
          if (job.getPid() != null && !job.getPid().isEmpty()) {
            ProcessExistenceChecker.requirePid(endpoint, job.getPid());
          } else if ("kill-process-by-cmd".equals(scenario)) {
            ProcessExistenceChecker.requireProcessCmd(endpoint, chaos.getProcessCmd());
          } else if (ChaosScenarioCatalog.isProcessPidScenario(scenario)) {
            String processName = endpoint.getProcessName();
            if (processName == null || processName.isEmpty()) {
              processName = chaos.getProcessName();
            }
            ProcessExistenceChecker.requireProcessName(endpoint, processName);
          }
        } catch (Exception e) {
          failures.add(formatProcessFailure(endpoint, job.getPid(), chaos.getProcessCmd(), scenario, e));
        }
      }
    } catch (Exception e) {
      failures.add("[PROCESS] " + rootMessage(e));
    }
  }

  private static String formatProcessFailure(ChaosBladeEndpoint endpoint, String pid, String processCmd,
      String scenario, Exception e) {
    String host = endpoint.label();
    if (pid != null && !pid.isEmpty()) {
      return "[PROCESS] " + host + ": pid " + pid + " not found — set chaos.processId, sqlPort, or processCmd";
    }
    if ("kill-process-by-cmd".equals(scenario)) {
      return "[PROCESS] " + host + ": no process matches processCmd \"" + processCmd + "\"";
    }
    return "[PROCESS] " + host + ": " + rootMessage(e);
  }

  private static void collectDatabaseChecks(ExperimentConfig config, List<String> failures) {
    // InfluxDB 3.x TSBS uses HTTP /api/v3/query_sql — not JDBC DriverManager.
    if (isInfluxTsbs(config)) {
      collectInfluxHttpChecks(config, failures);
      return;
    }

    if (config.getConnections() != null && !config.getConnections().isEmpty()) {
      for (ConnectionEndpoint endpoint : config.getConnections()) {
        String label = endpoint.getName() != null && !endpoint.getName().isEmpty()
            ? endpoint.getName()
            : endpoint.getUrl();
        try {
          JdbcConnectionInfo info = JdbcConnectionInfo.fromEndpoint(endpoint);
          testJdbc(label, info);
        } catch (Exception e) {
          failures.add("[DATABASE] " + label + ": " + rootMessage(e));
        }
      }
      if (config.getConnections().size() > 1) {
        try {
          JdbcEndpointManager manager = JdbcConnectionResolver.resolveManager(config);
          try (java.sql.Connection conn = manager.openConnection()) {
            if (!conn.isValid(JDBC_VALIDATION_SEC)) {
              throw new IllegalStateException("connection.isValid returned false");
            }
          }
          log.info("Preflight JDBC load-balance open OK strategy={} endpoints={}",
              manager.getStrategy(), manager.getEndpoints().size());
        } catch (Exception e) {
          failures.add("[DATABASE] load-balance open: " + rootMessage(e));
        }
      }
      return;
    }

    try {
      JdbcConnectionInfo info = JdbcConnectionResolver.resolve(config);
      testJdbc(config.getDriver().getPropertiesFile(), info);
    } catch (Exception e) {
      failures.add("[DATABASE] " + rootMessage(e));
    }
  }

  private static boolean isInfluxTsbs(ExperimentConfig config) {
    if (config.getDriver() == null || !"tsbs".equalsIgnoreCase(config.getDriver().getType())) {
      return false;
    }
    TsbsConfig tsbs = config.getDriver().getTsbs();
    if (tsbs == null || tsbs.getTarget() == null) {
      return false;
    }
    try {
      return TsbsTarget.parse(tsbs.getTarget()) == TsbsTarget.INFLUXDB;
    } catch (Exception e) {
      return false;
    }
  }

  private static void collectInfluxHttpChecks(ExperimentConfig config, List<String> failures) {
    String dbName = "benchmark";
    if (config.getDriver() != null && config.getDriver().getTsbs() != null
        && config.getDriver().getTsbs().getDbName() != null
        && !config.getDriver().getTsbs().getDbName().trim().isEmpty()) {
      dbName = config.getDriver().getTsbs().getDbName().trim();
    }
    List<JdbcConnectionInfo> endpoints = new ArrayList<JdbcConnectionInfo>();
    try {
      if (config.getConnections() != null && !config.getConnections().isEmpty()) {
        for (ConnectionEndpoint endpoint : config.getConnections()) {
          endpoints.add(JdbcConnectionInfo.fromEndpoint(endpoint));
        }
      } else {
        endpoints.add(JdbcConnectionResolver.resolve(config));
      }
    } catch (Exception e) {
      failures.add("[DATABASE] influx resolve: " + rootMessage(e));
      return;
    }
    for (JdbcConnectionInfo info : endpoints) {
      String label = info.getName() != null && !info.getName().isEmpty()
          ? info.getName()
          : info.getUrl();
      try {
        List<JdbcConnectionInfo> one = new ArrayList<JdbcConnectionInfo>();
        one.add(info);
        InfluxSqlExecutor.execSql(one, dbName, "SHOW TABLES");
        log.info("Preflight InfluxDB HTTP SQL OK [{}] {} db={}", label, info.getUrl(), dbName);
      } catch (Exception e) {
        failures.add("[DATABASE] " + label + ": " + rootMessage(e));
      }
    }
  }

  private static void testJdbc(String label, JdbcConnectionInfo info) throws Exception {
    try (Connection conn = JdbcConnectionResolver.open(info)) {
      if (!conn.isValid(JDBC_VALIDATION_SEC)) {
        throw new IllegalStateException("connection.isValid returned false");
      }
    }
    log.info("Preflight database OK [{}] {}", label, info.getUrl());
  }

  private static void collectChaosBladeChecks(ChaosConfig chaos, List<String> failures) {
    try {
      List<ChaosBladeInjectionJob> jobs = ChaosBladePlanResolver.resolveAllJobs(chaos);
      boolean allInjectCommand = !jobs.isEmpty();
      for (ChaosBladeInjectionJob job : jobs) {
        if (!job.hasInjectCommand()) {
          allInjectCommand = false;
          break;
        }
      }
      Set<String> verifiedEndpoints = new HashSet<String>();
      ChaosBladeRunner runner = new ChaosBladeRunner();

      for (ChaosBladeInjectionJob job : jobs) {
        ChaosBladeEndpoint endpoint = job.getEndpoint();
        String key = endpoint.label() + "|" + endpoint.getBladePath();
        if (verifiedEndpoints.contains(key)) {
          continue;
        }
        verifiedEndpoints.add(key);
        try {
          if (endpoint.isRemote()) {
            int sshCode = ChaosSshExecutor.runRemoteShell(endpoint, "true");
            if (sshCode != 0) {
              throw new IllegalStateException("SSH failed (exit " + sshCode + ")");
            }
          }
          // TiDB/OB lab paths use injectCommand (systemctl/pkill) and never invoke blade.
          if (allInjectCommand || job.hasInjectCommand()) {
            log.info("Preflight SSH OK [{}] (injectCommand set; skip blade binary check)",
                endpoint.label());
            continue;
          }
          ChaosBladeRunner.ExecResult version = runner.verifyAvailable(endpoint);
          if (!endpoint.isRemote()) {
            String blade = ChaosBladePathResolver.resolveLocalExecutable(endpoint.getBladePath());
            ChaosBladePathResolver.requireWritableDataDir(blade);
          } else {
            verifyRemoteDataDirWritable(endpoint);
          }
          log.info("Preflight chaosblade OK [{}] {}", endpoint.label(),
              firstLine(version.getStdout()));
        } catch (Exception e) {
          failures.add(formatChaosBladeFailure(endpoint, e));
        }
      }
    } catch (Exception e) {
      failures.add("[CHAOSBLADE] " + rootMessage(e));
    }
  }

  private static void collectChaosCycleChecks(ChaosConfig chaos, List<String> failures) {
    if (!chaos.isCyclic()) {
      return;
    }
    if (chaos.getCycleIntervalSec() < 1) {
      failures.add("[CHAOS] cycleIntervalSec must be >= 1 when using cyclic fault injection");
      return;
    }
    String scenario = chaos.getScenario() != null ? chaos.getScenario().trim().toLowerCase() : "";
    if (!ChaosScenarioCatalog.isReversible(scenario) && !hasRecoverCommand(chaos)) {
      failures.add("[CHAOS] cyclic mode with irreversible scenario \"" + scenario
          + "\" requires chaos.recoverCommand or bladeTargets[].recoverCommand "
          + "to restart the node after each fault");
    }
  }

  /** Top-level recoverCommand, or every bladeTarget has its own recoverCommand. */
  private static boolean hasRecoverCommand(ChaosConfig chaos) {
    if (chaos.getRecoverCommand() != null && !chaos.getRecoverCommand().trim().isEmpty()) {
      return true;
    }
    if (chaos.getBladeTargets() == null || chaos.getBladeTargets().isEmpty()) {
      return false;
    }
    for (ChaosBladeTarget target : chaos.getBladeTargets()) {
      if (target == null || target.getRecoverCommand() == null
          || target.getRecoverCommand().trim().isEmpty()) {
        return false;
      }
    }
    return true;
  }

  private static String formatChaosBladeFailure(ChaosBladeEndpoint endpoint, Exception e) {
    String host = endpoint.label();
    String bladePath = endpoint.getBladePath();
    String msg = rootMessage(e);
    if (isBladeNotFound(msg)) {
      return "[CHAOSBLADE] " + host + ": blade not found (bladePath=" + bladePath + "). "
          + "Run: " + ChaosBladePathResolver.installChaosBladeScriptPath()
          + " or set chaos.bladePath";
    }
    if (endpoint.isRemote() && msg.contains("SSH")) {
      return "[CHAOSBLADE] " + host + ": " + msg + " — check sshUser, targetHost, sshIdentityFile";
    }
    if (msg.contains("readonly database") || msg.contains("data directory not writable")) {
      return "[CHAOSBLADE] " + host + ": " + msg
          + " — install writable copy: " + ChaosBladePathResolver.installChaosBladeScriptPath()
          + " ; avoid blade in /usr/local/bin or root-owned chaosblade.dat";
    }
    return "[CHAOSBLADE] " + host + ": " + msg;
  }

  private static void verifyRemoteDataDirWritable(ChaosBladeEndpoint endpoint) throws Exception {
    String blade = endpoint.getBladePath();
    if (ChaosBladePathResolver.isAutoDiscover(blade)) {
      blade = "blade";
    }
    String script = "b=" + shellQuote(blade) + "; "
        + "d=$(dirname \"$(command -v \"$b\" 2>/dev/null || echo \"$b\")\"); "
        + "test -d \"$d\" || exit 2; "
        + "test -w \"$d\" || exit 3; "
        + "f=\"$d/" + ChaosBladePathResolver.DATA_FILE + "\"; "
        + "test ! -e \"$f\" || test -w \"$f\" || exit 4";
    int code = ChaosSshExecutor.runRemoteShell(endpoint, script);
    if (code == 3) {
      throw new IllegalStateException("remote chaosblade directory not writable");
    }
    if (code == 4) {
      throw new IllegalStateException("remote " + ChaosBladePathResolver.DATA_FILE + " not writable"
          + " (remove root-owned file on target host)");
    }
    if (code != 0) {
      throw new IllegalStateException("remote chaosblade data dir check failed (exit " + code + ")");
    }
  }

  private static String shellQuote(String value) {
    if (value == null) {
      return "''";
    }
    return "'" + value.replace("'", "'\"'\"'") + "'";
  }

  private static boolean isBladeNotFound(String msg) {
    if (msg == null) {
      return false;
    }
    return msg.contains("blade executable not found")
        || msg.contains("chaosblade CLI not found")
        || msg.contains("Cannot execute chaosblade")
        || msg.contains("file not found");
  }

  private static String rootMessage(Exception e) {
    String msg = e.getMessage();
    if (msg != null && !msg.isEmpty()) {
      return msg;
    }
    return e.getClass().getSimpleName();
  }

  private static String firstLine(String text) {
    if (text == null || text.isEmpty()) {
      return "";
    }
    int idx = text.indexOf('\n');
    return idx >= 0 ? text.substring(0, idx) : text;
  }
}
