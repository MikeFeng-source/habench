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

package com.github.habench.control.orchestrator;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.bench.util.DriverMetricsBridge;
import com.github.habench.control.chaos.ChaosCycleRunner;
import com.github.habench.control.chaos.ChaosInjectionResult;
import com.github.habench.control.chaos.ChaosOrchestrator;
import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.control.experiment.ExperimentPhase;
import com.github.habench.control.experiment.PhaseConfig;
import com.github.habench.control.preflight.ExperimentPreflightChecker;
import com.github.habench.bench.DriverRegistry;
import com.github.habench.bench.spi.DriverStatus;
import com.github.habench.bench.spi.LoadContext;
import com.github.habench.bench.spi.LoadDriver;
import com.github.habench.bench.governor.GovernorManager;
import com.github.habench.control.ha.RecoveryDetector;
import com.github.habench.control.ha.RecoveryResult;
import com.github.habench.report.ExperimentMarkdownReportGenerator;
import com.github.habench.report.ExperimentReportWriter;
import com.github.habench.ui.ExperimentStatePublisher;
import com.github.habench.bench.util.JdbcConnectionResolver;
import com.github.habench.bench.util.JdbcEndpointManager;
import com.github.habench.control.ha.InsertHaExperimentSupport;
import com.github.habench.metric.HostMetricsRemoteCollector;
import com.github.habench.metric.MetricFormat;
import com.github.habench.control.verify.ConsistencyVerifier;
import com.github.habench.control.verify.DataSnapshot;
import com.github.habench.control.verify.SnapshotService;
import com.github.habench.control.verify.VerifyResult;

/**
 * Drives an HA experiment through the lifecycle defined in ARCHITECTURE.md section 5.
 */
public final class ExperimentOrchestrator {
  private static final Logger log = LogManager.getLogger(ExperimentOrchestrator.class);

  private final GovernorManager governorManager = new GovernorManager();
  private final SnapshotService snapshotService = new SnapshotService();
  private final RecoveryDetector recoveryDetector = new RecoveryDetector();
  private final ChaosOrchestrator chaosOrchestrator = new ChaosOrchestrator();
  private final ChaosCycleRunner chaosCycleRunner = new ChaosCycleRunner(chaosOrchestrator);
  private final ConsistencyVerifier consistencyVerifier = new ConsistencyVerifier();

  public ExperimentRun run(ExperimentConfig config) throws Exception {
    ExperimentPreflightChecker.validate(config);

    String experimentId = config.getName() + "-"
        + new SimpleDateFormat("yyyyMMddHHmmss").format(new Date());
    ExperimentRun run = new ExperimentRun(experimentId, config);
    ExperimentRegistry.setLastRun(run);
    ExperimentStatePublisher.publish(run);

    String driverType = config.getDriver().getType();
    LoadDriver driver = DriverRegistry.resolve(driverType);
    if (driver == null) {
      throw new IllegalArgumentException("unsupported driver type: " + driverType);
    }

    LoadContext ctx = new LoadContext(config, config.getDriver().getPropertiesFile());
    JdbcEndpointManager jdbc = JdbcConnectionResolver.resolveManager(config);
    PhaseConfig phases = config.getPhases();
    HostMetricsRemoteCollector hostMetrics = HostMetricsRemoteCollector.maybeCreate(run);

    try {
      transition(run, ExperimentPhase.CREATED, "experiment created");
      transition(run, ExperimentPhase.PREPARING, "driver.prepare()");
      driver.prepare(ctx);
      if (config.getChaos().isEnabled() && config.getChaos().isDockerMode()) {
        run.addEvent(ExperimentPhase.PREPARING, "ensuring docker sample cluster");
        ExperimentStatePublisher.publish(run);
        chaosOrchestrator.ensureDockerCluster(config.getChaos());
      }

      applyOrchestratorJvmOverrides(phases, config.getDriver().getPropertiesFile());
      governorManager.configure(config.getGovernor(), driverType);

      // TSBS write-burst + full RPO window: baseline must start before load.
      // Per-fault RPO skips this (short window around each inject instead).
      if (InsertHaExperimentSupport.isActive(config)
          && InsertHaExperimentSupport.isWriteBurstDriver(config)
          && !InsertHaExperimentSupport.isPerFaultRpoWindow(config)) {
        InsertHaExperimentSupport.beginAccountingWindow(driver, jdbc, run, config, snapshotService);
        run.addEvent(ExperimentPhase.PREPARING,
            "insert HA full accounting window (write-burst before load)");
        ExperimentStatePublisher.publish(run);
      }

      if (hostMetrics != null) {
        hostMetrics.startQuietly();
      }

      transition(run, ExperimentPhase.WARMING_UP, "starting load + governor");
      governorManager.startAll();
      driver.start(ctx);
      if (phases.getLoadDurationSec() > 0) {
        runTimedLoad(run, config, phases, jdbc, driver);
      } else {
        waitWarmup(phases, config, driver);
        transition(run, ExperimentPhase.STEADY, "baseline window");
        if (InsertHaExperimentSupport.isActive(config)
            && !InsertHaExperimentSupport.isWriteBurstDriver(config)
            && !InsertHaExperimentSupport.isPerFaultRpoWindow(config)) {
          // Legacy full-run RPO window (drifts on long HA). Default is per-fault.
          InsertHaExperimentSupport.beginAccountingWindow(driver, jdbc, run, config, snapshotService);
          run.addEvent(ExperimentPhase.STEADY, "insert HA full accounting window opened");
          ExperimentStatePublisher.publish(run);
        } else if (InsertHaExperimentSupport.isActive(config)
            && InsertHaExperimentSupport.isPerFaultRpoWindow(config)
            && !InsertHaExperimentSupport.isWriteBurstDriver(config)) {
          run.addEvent(ExperimentPhase.STEADY,
              "insert HA per-fault RPO (short window at each inject; skip full-run accounting)");
          ExperimentStatePublisher.publish(run);
        } else if (!InsertHaExperimentSupport.isActive(config)) {
          run.setBaselineSuccessCount(successCount(config));
          if (config.getSnapshot().isEnabled()) {
            DataSnapshot baseline = snapshotService.capture(jdbc, config.getSnapshot());
            run.setBaselineSnapshot(baseline);
            run.addEvent(ExperimentPhase.STEADY, "baseline snapshot captured");
            ExperimentStatePublisher.publish(run);
          }
        } else if (InsertHaExperimentSupport.isActive(config)
            && InsertHaExperimentSupport.isWriteBurstDriver(config)
            && InsertHaExperimentSupport.isPerFaultRpoWindow(config)) {
          run.addEvent(ExperimentPhase.STEADY,
              "insert HA write-burst + per-fault RPO (window opens at each inject)");
          ExperimentStatePublisher.publish(run);
        } else {
          run.addEvent(ExperimentPhase.STEADY,
              "insert HA write-burst: full accounting window already open");
          ExperimentStatePublisher.publish(run);
        }
        sleepSec(phases.getSteadySec(), driver);
        captureAndPublishSteadyTps(run, config, phases, driver);

        if (config.getChaos().isEnabled()) {
          if (ChaosCycleRunner.isCyclic(config.getChaos())) {
            long cycleDeadline = System.currentTimeMillis() + phases.getPostSteadySec() * 1000L;
            chaosCycleRunner.run(run, cycleDeadline, driver);
            if (InsertHaExperimentSupport.isPerFaultRpoWindow(config)
                && !run.getFaultRpoSamples().isEmpty()) {
              run.addEvent(ExperimentPhase.STEADY_POST,
                  "per-fault RPO captured per cycle; skip full-run post snapshot");
              ExperimentStatePublisher.publish(run);
            } else {
              capturePostSnapshot(run, config, jdbc, driver);
            }
          } else {
            runHaFaultPath(run, config, phases, jdbc, driver);
          }
        } else {
          run.addEvent(ExperimentPhase.STEADY, "chaos disabled, skipping fault phases");
          transition(run, ExperimentPhase.STEADY_POST, "post-steady without fault");
          sleepSec(phases.getPostSteadySec(), driver);
          capturePostSnapshot(run, config, jdbc, driver);
        }
      }

      ensureDriverHealthy(driver);
      transition(run, ExperimentPhase.VERIFYING, "consistency + RPO/RTO");
      VerifyResult verify = consistencyVerifier.verify(run, config.getVerify());
      run.setVerifyResult(verify);
      finalizeReport(run, verify);
      ExperimentStatePublisher.publish(run);

      if (!verify.isPassed()) {
        fetchHostMetricsQuietly(hostMetrics, run);
        fail(run, verify.getMessage());
        return run;
      }

      transition(run, ExperimentPhase.COMPLETED, "experiment completed");
      fetchHostMetricsQuietly(hostMetrics, run);
      java.io.File leanReport = ExperimentReportWriter.write(run);
      log.info("Experiment '{}' completed, report written to {}", experimentId, leanReport.getPath());
      ExperimentMarkdownReportGenerator.maybeGenerate(run, leanReport);
      return run;
    } catch (Throwable t) {
      fetchHostMetricsQuietly(hostMetrics, run);
      fail(run, t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName());
      if (t instanceof Exception) {
        throw (Exception) t;
      }
      throw new Exception(t);
    } finally {
      fetchHostMetricsQuietly(hostMetrics, run);
      destroyChaosQuietly(run);
      if (run != null && run.getConfig() != null) {
        chaosOrchestrator.stopDockerClusterQuietly(run.getConfig().getChaos());
      }
      stopDriverQuietly(driver);
      governorManager.stopAll();
      clearOrchestratorJvmOverrides();
      try {
        if (run.getPhase() != ExperimentPhase.COMPLETED && run.getPhase() != ExperimentPhase.FAILED) {
          ExperimentReportWriter.write(run);
        }
      } catch (Exception e) {
        log.warn("Failed to write partial report: {}", e.getMessage());
      }
    }
  }

  private void runHaFaultPath(ExperimentRun run, ExperimentConfig config, PhaseConfig phases,
      JdbcEndpointManager jdbc, LoadDriver driver) throws Exception {
    boolean loadPausedForFault = false;
    boolean perFaultRpo = InsertHaExperimentSupport.isActive(config)
        && InsertHaExperimentSupport.isPerFaultRpoWindow(config);
    if (InsertHaExperimentSupport.isActive(config)) {
      loadPausedForFault = InsertHaExperimentSupport.quiesceBeforeFault(driver, config);
      if (loadPausedForFault) {
        run.addEvent(ExperimentPhase.FAULT_INJECTING, "insert HA quiesced before fault");
      } else {
        run.addEvent(ExperimentPhase.FAULT_INJECTING,
            "insert HA continuous load during fault (no pre-fault quiesce)");
      }
      if (perFaultRpo) {
        InsertHaExperimentSupport.openFaultRpoWindow(driver, jdbc, run, config, snapshotService, 1,
            !loadPausedForFault);
        run.addEvent(ExperimentPhase.FAULT_INJECTING, "per-fault RPO window opened");
      }
      ExperimentStatePublisher.publish(run);
    }
    transition(run, ExperimentPhase.FAULT_INJECTING, "chaos inject");
    ChaosInjectionResult injection = chaosOrchestrator.inject(config.getChaos());
    if (!injection.isSuccess()) {
      throw new IllegalStateException("chaos inject failed: " + injection.getMessage());
    }
    run.setChaosInjection(injection);
    run.setFaultInjectTs(injection.getInjectTs());
    String injectMsg = describeInjection(injection);
    run.addEvent(ExperimentPhase.FAULT_INJECTING, injectMsg);
    ExperimentStatePublisher.publish(run);

    // No soft-reconnect after inject: only workers that hit dead connections reconnect.

    if (loadPausedForFault) {
      InsertHaExperimentSupport.resume(driver);
      run.addEvent(ExperimentPhase.FAULT_INJECTING, "insert HA load resumed for RTO observation");
      ExperimentStatePublisher.publish(run);
    }

    transition(run, ExperimentPhase.DEGRADED, "observing degradation");
    run.addEvent(ExperimentPhase.DEGRADED, "monitoring tpm drop");

    transition(run, ExperimentPhase.RECOVERING, "awaiting recovery");
    long injectTs = injection.getInjectTs() > 0 ? injection.getInjectTs() : run.getFaultInjectTs();
    RecoveryResult recovery = recoveryDetector.awaitRecovery(run.getSteadyTps(), phases,
        config.getChaos(), injectTs);
    run.setFaultDegradedTs(recovery.getDegradedTs());
    run.setFaultRecoverTs(recovery.getRecoveredTs());
    long rtoMs = RecoveryDetector.computeRtoMs(injectTs, recovery);
    run.addCycleRtoMs(rtoMs);
    run.getReport().setRtoMs(rtoMs);
    ExperimentStatePublisher.publish(run);

    if (!recovery.isRecovered()) {
      throw new IllegalStateException(recovery.getMessage());
    }
    run.addEvent(ExperimentPhase.RECOVERING,
        recovery.getMessage() + " (rtoMs=" + rtoMs + ")");

    destroyChaosAfterRecovery(run);
    ChaosCycleRunner.clearJdbcBlacklist(driver);

    if (perFaultRpo) {
      InsertHaExperimentSupport.closeFaultRpoWindow(driver, jdbc, run, config, snapshotService, 1);
      run.addEvent(ExperimentPhase.RECOVERING, "per-fault RPO window closed");
      ExperimentStatePublisher.publish(run);
    }

    transition(run, ExperimentPhase.STEADY_POST, "post-recovery steady window");
    sleepSec(phases.getPostSteadySec(), driver);
    if (!perFaultRpo || run.getFaultRpoSamples().isEmpty()) {
      capturePostSnapshot(run, config, jdbc, driver);
    } else {
      run.addEvent(ExperimentPhase.STEADY_POST,
          "per-fault RPO already captured; skip full-run post snapshot");
      ExperimentStatePublisher.publish(run);
    }
  }

  private void capturePostSnapshot(ExperimentRun run, ExperimentConfig config,
      JdbcEndpointManager jdbc, LoadDriver driver) throws Exception {
    run.setPostSuccessCount(successCount(config));
    if (!config.getSnapshot().isEnabled()) {
      return;
    }
    if (InsertHaExperimentSupport.isActive(config)) {
      run.setPostSnapshot(
          InsertHaExperimentSupport.captureFinalSnapshot(driver, jdbc, config, snapshotService));
      run.addEvent(ExperimentPhase.STEADY_POST, "insert HA final snapshot captured");
    } else {
      run.setPostSnapshot(snapshotService.capture(jdbc, config.getSnapshot()));
      run.addEvent(ExperimentPhase.STEADY_POST, "post snapshot captured");
    }
    ExperimentStatePublisher.publish(run);
  }

  private void finalizeReport(ExperimentRun run, VerifyResult verify) {
    ExperimentReport report = run.getReport();
    report.setVerifyPassed(verify.isPassed());
    report.setVerifyMessage(verify.getMessage());
    report.setRpoRequests(verify.getRpoRequests());

    if (!run.getFaultRpoSamples().isEmpty()) {
      long accounted = InsertHaExperimentSupport.sumAccounted(run.getFaultRpoSamples());
      long worstAbs = 0L;
      for (com.github.habench.control.verify.FaultRpoSample s : run.getFaultRpoSamples()) {
        if (s != null && s.getAbsDelta() > worstAbs) {
          worstAbs = s.getAbsDelta();
        }
      }
      report.setAccountedInserts(accounted);
      report.setRpoDataRows(worstAbs);
      report.setRpoRequests(InsertHaExperimentSupport.worstMissing(run.getFaultRpoSamples()));
    } else if (run.getBaselineSnapshot() != null && run.getPostSnapshot() != null) {
      if (InsertHaExperimentSupport.isActive(run.getConfig())) {
        long baselineTotal = sumRows(run.getBaselineSnapshot());
        long postTotal = sumRows(run.getPostSnapshot());
        long accounted = 0L;
        if (verify.getInsertAudits() != null) {
          for (VerifyResult.InsertTableAudit audit : verify.getInsertAudits()) {
            accounted += audit.getAccountedInserts();
          }
        }
        report.setAccountedInserts(accounted);
        report.setRpoDataRows(Math.abs(postTotal - baselineTotal - accounted));
      } else {
        report.setRpoDataRows(snapshotService.sumAbsDelta(
            snapshotService.diff(run.getBaselineSnapshot(), run.getPostSnapshot())));
      }
    }

    // Prefer RTO already measured per fault (single or worst cyclic). Fallback keeps legacy
    // timestamp math but never spans first-inject→last-recover across cycles.
    if (report.getRtoMs() < 0 && !run.getCycleRtoMs().isEmpty()) {
      long worst = -1L;
      for (Long sample : run.getCycleRtoMs()) {
        if (sample != null && sample >= worst) {
          worst = sample;
        }
      }
      report.setRtoMs(worst);
    } else if (report.getRtoMs() < 0 && run.getFaultInjectTs() > 0
        && run.getFaultRecoverTs() >= run.getFaultInjectTs()) {
      report.setRtoMs(RecoveryDetector.computeRtoMs(run.getFaultInjectTs(),
          run.getFaultDegradedTs(), run.getFaultRecoverTs()));
    }
    if (report.getNodeRestartMs() < 0 && !run.getCycleNodeRestartMs().isEmpty()) {
      long worstRestart = -1L;
      for (Long sample : run.getCycleNodeRestartMs()) {
        if (sample != null && sample >= worstRestart) {
          worstRestart = sample;
        }
      }
      report.setNodeRestartMs(worstRestart);
    }
    run.setReport(report);
  }

  private void transition(ExperimentRun run, ExperimentPhase phase, String message) {
    run.setPhase(phase);
    run.addEvent(phase, message);
    ExperimentStatePublisher.publish(run);
    log.info("Experiment '{}' -> {} ({})", run.getExperimentId(), phase, message);
  }

  private void fetchHostMetricsQuietly(HostMetricsRemoteCollector hostMetrics, ExperimentRun run) {
    if (hostMetrics == null || run == null) {
      return;
    }
    try {
      java.io.File outDir = ExperimentMarkdownReportGenerator.resolveReportOutDir(run);
      hostMetrics.stopAndFetchQuietly(outDir);
    } catch (Exception e) {
      log.warn("host metrics fetch failed: {}", e.getMessage());
    }
  }

  private void fail(ExperimentRun run, String reason) {
    run.setFailureReason(reason);
    transition(run, ExperimentPhase.FAILED, reason);
    log.error("Experiment '{}' failed: {}", run.getExperimentId(), reason);
    try {
      java.io.File leanReport = ExperimentReportWriter.write(run);
      ExperimentMarkdownReportGenerator.maybeGenerate(run, leanReport);
    } catch (Exception e) {
      log.warn("Failed to write failure report: {}", e.getMessage());
    }
  }

  private void runTimedLoad(ExperimentRun run, ExperimentConfig config, PhaseConfig phases,
      JdbcEndpointManager jdbc, LoadDriver driver) throws Exception {
    int totalSec = phases.getLoadDurationSec();
    int warmupSec = Math.min(phases.getWarmingUpSec(), totalSec);
    long deadlineMs = System.currentTimeMillis() + totalSec * 1000L;
    log.info("Timed load window: {}s (warmup {}s)", totalSec, warmupSec);

    waitWarmupWindow(phases, config, warmupSec, false, driver);

    transition(run, ExperimentPhase.STEADY, "timed load steady window");
    if (InsertHaExperimentSupport.isActive(config)
        && !InsertHaExperimentSupport.isWriteBurstDriver(config)
        && !InsertHaExperimentSupport.isPerFaultRpoWindow(config)) {
      InsertHaExperimentSupport.beginAccountingWindow(driver, jdbc, run, config, snapshotService);
      run.addEvent(ExperimentPhase.STEADY, "insert HA full accounting window opened");
      ExperimentStatePublisher.publish(run);
    } else if (InsertHaExperimentSupport.isActive(config)
        && InsertHaExperimentSupport.isPerFaultRpoWindow(config)
        && !InsertHaExperimentSupport.isWriteBurstDriver(config)) {
      run.addEvent(ExperimentPhase.STEADY,
          "insert HA per-fault RPO (short window at each inject; skip full-run accounting)");
      ExperimentStatePublisher.publish(run);
    } else if (!InsertHaExperimentSupport.isActive(config)) {
      run.setBaselineSuccessCount(successCount(config));
      if (config.getSnapshot().isEnabled()) {
        DataSnapshot baseline = snapshotService.capture(jdbc, config.getSnapshot());
        run.setBaselineSnapshot(baseline);
        run.addEvent(ExperimentPhase.STEADY, "baseline snapshot captured");
        ExperimentStatePublisher.publish(run);
      }
    } else if (InsertHaExperimentSupport.isWriteBurstDriver(config)
        && InsertHaExperimentSupport.isPerFaultRpoWindow(config)) {
      run.addEvent(ExperimentPhase.STEADY,
          "insert HA write-burst + per-fault RPO (window opens at each inject)");
      ExperimentStatePublisher.publish(run);
    } else {
      run.addEvent(ExperimentPhase.STEADY,
          "insert HA write-burst: full accounting window already open");
      ExperimentStatePublisher.publish(run);
    }

    long remainingMs = deadlineMs - System.currentTimeMillis();
    if (remainingMs > 0 && !ChaosCycleRunner.isCyclic(config.getChaos())) {
      long deadline = System.currentTimeMillis() + remainingMs;
      while (System.currentTimeMillis() < deadline) {
        ensureDriverHealthy(driver);
        long left = deadline - System.currentTimeMillis();
        Thread.sleep(Math.min(2000L, Math.max(1L, left)));
      }
    }
    ensureDriverHealthy(driver);
    captureAndPublishSteadyTps(run, config, phases, driver);

    if (config.getChaos().isEnabled()) {
      if (ChaosCycleRunner.isCyclic(config.getChaos())) {
        chaosCycleRunner.run(run, deadlineMs, driver);
        if (InsertHaExperimentSupport.isPerFaultRpoWindow(config)
            && !run.getFaultRpoSamples().isEmpty()) {
          run.addEvent(ExperimentPhase.STEADY_POST,
              "per-fault RPO captured per cycle; skip full-run post snapshot");
          ExperimentStatePublisher.publish(run);
        } else {
          capturePostSnapshot(run, config, jdbc, driver);
        }
      } else {
        runHaFaultPath(run, config, phases, jdbc, driver);
      }
    } else {
      run.addEvent(ExperimentPhase.STEADY, "timed load complete");
      transition(run, ExperimentPhase.STEADY_POST, "post-steady without fault");
      capturePostSnapshot(run, config, jdbc, driver);
    }
    // Sustained TSBS (loopData) keeps writers alive until stop — halt before verify.
    if (isSustainedTsbsLoop(config)) {
      run.addEvent(ExperimentPhase.STEADY_POST, "stopping sustained TSBS load after timed window");
      ExperimentStatePublisher.publish(run);
      stopDriverQuietly(driver);
    }
  }

  private static boolean isSustainedTsbsLoop(ExperimentConfig config) {
    if (config == null || config.getDriver() == null || config.getDriver().getTsbs() == null) {
      return false;
    }
    return "tsbs".equalsIgnoreCase(config.getDriver().getType())
        && config.getDriver().getTsbs().isLoopData();
  }

  private static long sumRows(DataSnapshot snapshot) {
    long sum = 0;
    for (long count : snapshot.getRowCounts().values()) {
      sum += count;
    }
    return sum;
  }

  private void waitWarmup(PhaseConfig phases, ExperimentConfig config, LoadDriver driver)
      throws Exception {
    waitWarmupWindow(phases, config, phases.getWarmingUpSec(), phases.isWarmupEarlyExit(), driver);
  }

  private void waitWarmupWindow(PhaseConfig phases, ExperimentConfig config, int warmupSec,
      boolean allowEarlyExit, LoadDriver driver) throws Exception {
    if (warmupSec <= 0) {
      ensureDriverHealthy(driver);
      return;
    }
    long deadline = System.currentTimeMillis() + warmupSec * 1000L;
    boolean sysbench = DriverMetricsBridge.isSysbench(config);
    while (System.currentTimeMillis() < deadline) {
      ensureDriverHealthy(driver);
      if (allowEarlyExit) {
        Map<String, Object> snap = DriverMetricsBridge.snapshot(config);
        String phase = String.valueOf(snap.get("phase"));
        double tps = snap.get("tps") instanceof Number ? ((Number) snap.get("tps")).doubleValue() : 0;
        boolean ready = sysbench ? "RUNNING".equals(phase) && tps > 0
            : "MEASURING".equals(phase) && tps > 0;
        if (ready) {
          log.info("Warmup complete (early): phase={} tps={}", phase, tps);
          return;
        }
      }
      Thread.sleep(2000L);
    }
    ensureDriverHealthy(driver);
    log.info("Warmup window elapsed ({}s), continuing", warmupSec);
  }

  /**
   * Sample steady TPS baseline and push to UI immediately. Cyclic chaos waits
   * {@code cycleIntervalSec} before first inject; without this publish the HA page
   * keeps showing 稳态 TPS = 0 for that whole wait.
   */
  private void captureAndPublishSteadyTps(ExperimentRun run, ExperimentConfig config,
      PhaseConfig phases, LoadDriver driver) throws Exception {
    double baseline = sampleSteadyTps(config, phases, driver);
    run.setSteadyTps(baseline);
    run.getReport().setSteadyTps(baseline);
    run.addEvent(ExperimentPhase.STEADY, "steady TPS baseline=" + baseline);
    ExperimentStatePublisher.publish(run);
  }

  private double sampleTps(ExperimentConfig config) {
    Object tpsObj = DriverMetricsBridge.snapshot(config).get("tps");
    double raw = tpsObj instanceof Number ? ((Number) tpsObj).doubleValue() : 0.0;
    return MetricFormat.round1(raw);
  }

  /**
   * Steady baseline: average TPS over {@link PhaseConfig#getSteadyTpsSampleSec()} (2s poll).
   * Skips leading zeros (post-quiesce climb) so the baseline matches sustained load.
   */
  private double sampleSteadyTps(ExperimentConfig config, PhaseConfig phases, LoadDriver driver)
      throws Exception {
    int windowSec = phases != null ? phases.getSteadyTpsSampleSec() : 0;
    if (windowSec <= 0) {
      return sampleTps(config);
    }
    final long pollMs = 2_000L;
    int maxSamples = Math.max(1, (int) Math.ceil(windowSec * 1000.0 / pollMs));
    java.util.ArrayList<Double> samples = new java.util.ArrayList<Double>();
    log.info("Sampling steady TPS baseline over {}s ({} samples, skip leading zeros)",
        windowSec, maxSamples);
    for (int i = 0; i < maxSamples; i++) {
      ensureDriverHealthy(driver);
      double tps = sampleTps(config);
      if (tps > 0 || !samples.isEmpty()) {
        samples.add(tps);
      }
      if (i + 1 < maxSamples) {
        Thread.sleep(pollMs);
      }
    }
    if (samples.isEmpty()) {
      double fallback = sampleTps(config);
      log.warn("Steady TPS window collected no positive samples; using instantaneous {}", fallback);
      return fallback;
    }
    double sum = 0;
    for (double s : samples) {
      sum += s;
    }
    double avg = MetricFormat.round1(sum / samples.size());
    log.info("Steady TPS baseline: avg={} from {} sample(s) over ~{}s", avg, samples.size(),
        windowSec);
    return avg;
  }

  private long successCount(ExperimentConfig config) {
    Map<String, Object> snap = DriverMetricsBridge.snapshot(config);
    long total = snap.get("total_transactions") instanceof Number
        ? ((Number) snap.get("total_transactions")).longValue()
        : 0;
    long errors = snap.get("total_errors") instanceof Number
        ? ((Number) snap.get("total_errors")).longValue()
        : 0;
    return Math.max(0, total - errors);
  }

  private static void sleepSec(int sec, LoadDriver driver) throws Exception {
    if (sec <= 0) {
      ensureDriverHealthy(driver);
      return;
    }
    long deadline = System.currentTimeMillis() + sec * 1000L;
    while (System.currentTimeMillis() < deadline) {
      ensureDriverHealthy(driver);
      long remaining = deadline - System.currentTimeMillis();
      Thread.sleep(Math.min(2000L, Math.max(1L, remaining)));
    }
    ensureDriverHealthy(driver);
  }

  private static void ensureDriverHealthy(LoadDriver driver) {
    if (driver == null) {
      return;
    }
    DriverStatus status = driver.status();
    if (status != null && status.getPhase() == DriverStatus.Phase.FAILED) {
      throw new IllegalStateException("load driver failed: " + status.getMessage());
    }
  }

  private static void applyOrchestratorJvmOverrides(PhaseConfig phases, String propsFile) {
    System.setProperty("prop", propsFile);
    System.setProperty("habench.orchestrated", "true");
    // Avoid embedded UI bind races; metrics go through UiIngestClient / external UIServer.
    System.setProperty("habench.externalUi", "true");
    int runMins = phases.getRunMinsOverride();
    if (phases.getLoadDurationSec() > 0) {
      // Cover warmup + load window (+ cushion) so Progress% is meaningful for TPCC.
      int totalSec = Math.max(60, phases.getWarmingUpSec() + phases.getLoadDurationSec() + 300);
      runMins = Math.max(1, (totalSec + 59) / 60);
    }
    System.setProperty("habench.runMins", String.valueOf(runMins));
    System.setProperty("habench.rampupMins", String.valueOf(phases.getRampupMinsOverride()));
  }

  private static void clearOrchestratorJvmOverrides() {
    System.clearProperty("habench.orchestrated");
    System.clearProperty("habench.externalUi");
    System.clearProperty("habench.runMins");
    System.clearProperty("habench.rampupMins");
  }

  private void destroyChaosAfterRecovery(ExperimentRun run) {
    if (run.isChaosDestroyed()) {
      return;
    }
    chaosOrchestrator.destroy(run.getConfig().getChaos(), run.getChaosInjection());
    run.setChaosDestroyed(true);
    run.addEvent(ExperimentPhase.RECOVERING, "chaos experiment destroyed after recovery");
    ExperimentStatePublisher.publish(run);
  }

  private void destroyChaosQuietly(ExperimentRun run) {
    if (run == null || run.isChaosDestroyed()) {
      return;
    }
    chaosOrchestrator.destroyQuietly(run.getConfig().getChaos(), run.getChaosInjection());
    run.setChaosDestroyed(true);
  }

  private static String describeInjection(ChaosInjectionResult injection) {
    StringBuilder sb = new StringBuilder("fault injected");
    if (injection.getScenario() != null) {
      sb.append(" scenario=").append(injection.getScenario());
    }
    if (injection.getUid() != null) {
      sb.append(" uid=").append(injection.getUid());
    }
    return sb.toString();
  }

  private static void stopDriverQuietly(LoadDriver driver) {
    try {
      driver.stop();
    } catch (Exception e) {
      LogManager.getLogger(ExperimentOrchestrator.class)
          .warn("Driver stop failed: {}", e.getMessage());
    }
  }
}
