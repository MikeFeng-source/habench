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

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.bench.spi.JdbcFailoverAware;
import com.github.habench.bench.spi.LoadDriver;
import com.github.habench.bench.util.JdbcEndpointManager;
import com.github.habench.control.experiment.ChaosBladeTarget;
import com.github.habench.control.experiment.ChaosConfig;
import com.github.habench.control.experiment.ExperimentPhase;
import com.github.habench.control.experiment.PhaseConfig;
import com.github.habench.control.ha.InsertHaExperimentSupport;
import com.github.habench.control.ha.RecoveryDetector;
import com.github.habench.control.ha.RecoveryResult;
import com.github.habench.control.orchestrator.ExperimentRun;
import com.github.habench.control.preflight.ProcessExistenceChecker;
import com.github.habench.control.verify.FaultRpoSample;
import com.github.habench.control.verify.SnapshotService;
import com.github.habench.ui.ExperimentStatePublisher;

/**
 * Repeating fault loop: wait {@code n} → inject → measure TPS RTO → recover node → …
 *
 * <p>Reported {@code rto_ms} is the <b>worst</b> per-cycle failover RTO (inject → TPS recovered),
 * not (first inject → last recover).
 */
public final class ChaosCycleRunner {
  private static final Logger log = LogManager.getLogger(ChaosCycleRunner.class);
  private static final int RECOVER_VERIFY_POLL_SEC = 3;

  private final ChaosOrchestrator orchestrator;
  private final RecoveryDetector recoveryDetector;
  private final SnapshotService snapshotService = new SnapshotService();

  public ChaosCycleRunner(ChaosOrchestrator orchestrator) {
    this(orchestrator, new RecoveryDetector());
  }

  public ChaosCycleRunner(ChaosOrchestrator orchestrator, RecoveryDetector recoveryDetector) {
    this.orchestrator = orchestrator;
    this.recoveryDetector = recoveryDetector != null ? recoveryDetector : new RecoveryDetector();
  }

  public static boolean isCyclic(ChaosConfig chaos) {
    return chaos != null && chaos.isEnabled() && chaos.getCycleIntervalSec() > 0;
  }

  /**
   * @param deadlineMs end time for cycles, or {@code 0} to use {@code cycleCount} only
   */
  public void run(ExperimentRun run, long deadlineMs, LoadDriver driver) throws Exception {
    ChaosConfig chaos = run.getConfig().getChaos();
    int intervalSec = chaos.getCycleIntervalSec();
    int maxCycles = chaos.getCycleCount();
    int cycle = 0;
    ChaosInjectionResult active = null;
    boolean insertHa = InsertHaExperimentSupport.isActive(run.getConfig());
    // Prefer unused bladeTargets within this experiment; reset after full coverage so later
    // cycles can rotate again while still avoiding an immediate consecutive repeat.
    Set<String> usedHosts = new LinkedHashSet<String>();

    log.info("Chaos cyclic mode: interval={}s maxCycles={} deadlineMs={}",
        intervalSec, maxCycles, deadlineMs);

    try {
      while (!pastDeadline(deadlineMs) && (maxCycles <= 0 || cycle < maxCycles)) {
        sleepSec(intervalSec);
        if (pastDeadline(deadlineMs)) {
          break;
        }

        boolean loadPausedForFault = false;
        boolean perFaultRpo = insertHa
            && InsertHaExperimentSupport.isPerFaultRpoWindow(run.getConfig());
        if (insertHa) {
          loadPausedForFault =
              InsertHaExperimentSupport.quiesceBeforeFault(driver, run.getConfig());
          if (loadPausedForFault) {
            run.addEvent(ExperimentPhase.FAULT_INJECTING,
                "cycle " + (cycle + 1) + ": insert HA quiesced before inject");
          } else {
            run.addEvent(ExperimentPhase.FAULT_INJECTING,
                "cycle " + (cycle + 1)
                    + ": insert HA continuous load during fault (no pre-fault quiesce)");
          }
          if (perFaultRpo) {
            JdbcEndpointManager jdbc = jdbcOf(driver);
            if (jdbc != null) {
              // Resume after open unless quiesceBeforeFault wants load paused through inject.
              InsertHaExperimentSupport.openFaultRpoWindow(driver, jdbc, run, run.getConfig(),
                  snapshotService, cycle + 1, !loadPausedForFault);
              run.addEvent(ExperimentPhase.FAULT_INJECTING,
                  "cycle " + (cycle + 1) + ": per-fault RPO window opened");
            }
          }
          ExperimentStatePublisher.publish(run);
        }

        transition(run, ExperimentPhase.FAULT_INJECTING,
            "cycle " + (cycle + 1) + ": wait " + intervalSec + "s, injecting");
        active = orchestrator.inject(chaos, usedHosts);
        if (!active.isSuccess()) {
          throw new IllegalStateException("chaos inject failed: " + active.getMessage());
        }
        rememberInjectedHosts(chaos, usedHosts, active);
        run.setChaosInjection(active);
        run.setChaosDestroyed(false);
        long injectTs = active.getInjectTs() > 0 ? active.getInjectTs() : System.currentTimeMillis();
        String injectMsg = describeInjection(cycle + 1, active);
        run.addEvent(ExperimentPhase.FAULT_INJECTING, injectMsg);
        // Stop counting sticky sessions that landed on the killed host (Open Total).
        abandonJdbcHostAccounting(driver, active);
        ExperimentStatePublisher.publish(run);

        // No soft-reconnect after inject: workers keep sticky sessions until they hit a
        // dead connection (real-client behaviour). Reactive reconnect then opens via JDBC.

        if (loadPausedForFault) {
          InsertHaExperimentSupport.resume(driver);
          run.addEvent(ExperimentPhase.FAULT_INJECTING,
              "cycle " + (cycle + 1) + ": insert HA load resumed for degraded window");
          ExperimentStatePublisher.publish(run);
        }

        transition(run, ExperimentPhase.RECOVERING,
            "cycle " + (cycle + 1) + ": measuring failover RTO (TPS recovery)");
        PhaseConfig phases = run.getConfig().getPhases();
        RecoveryResult recovery = recoveryDetector.awaitRecovery(run.getSteadyTps(), phases, chaos,
            injectTs);
        if (!recovery.isRecovered()) {
          throw new IllegalStateException(
              "cycle " + (cycle + 1) + " RTO detection failed: " + recovery.getMessage());
        }
        long cycleRto = RecoveryDetector.computeRtoMs(injectTs, recovery);
        run.addCycleRtoMs(cycleRto);
        // Keep timestamps / primary RTO for the worst cycle (HA report default).
        long primary = run.getReport().getRtoMs();
        if (primary < 0 || cycleRto >= primary) {
          run.setFaultInjectTs(injectTs);
          run.setFaultDegradedTs(recovery.getDegradedTs());
          run.setFaultRecoverTs(recovery.getRecoveredTs());
          run.getReport().setRtoMs(cycleRto);
        }
        run.addEvent(ExperimentPhase.RECOVERING,
            "cycle " + (cycle + 1) + " failover RTO=" + cycleRto + "ms (" + recovery.getMessage()
                + ")");
        ExperimentStatePublisher.publish(run);
        log.info("Chaos cycle {}: failover RTO={}ms (primary/worst={})",
            cycle + 1, cycleRto, run.getReport().getRtoMs());

        // Keep the node down for faultDuration (default = cycleInterval) after inject.
        // RTO is measured during this window; recover only after the hold elapses.
        holdFaultBeforeRecover(run, injectTs, chaos.resolveFaultDurationSec(), deadlineMs,
            cycle + 1);

        if (pastDeadline(deadlineMs)) {
          // Still recover the node before leaving the loop.
          transition(run, ExperimentPhase.RECOVERING,
              "cycle " + (cycle + 1) + ": recovering node after fault hold (deadline reached)");
          recordNodeRestart(run, chaos, active, cycle + 1);
          closePerFaultRpoIfNeeded(run, driver, insertHa, cycle + 1);
          run.setChaosDestroyed(true);
          clearJdbcBlacklist(driver);
          active = null;
          cycle++;
          break;
        }

        transition(run, ExperimentPhase.RECOVERING,
            "cycle " + (cycle + 1) + ": recovering node after fault hold");
        recordNodeRestart(run, chaos, active, cycle + 1);
        closePerFaultRpoIfNeeded(run, driver, insertHa, cycle + 1);
        run.setChaosDestroyed(true);
        clearJdbcBlacklist(driver);
        ExperimentStatePublisher.publish(run);
        active = null;
        cycle++;
      }
      transition(run, ExperimentPhase.STEADY_POST,
          "chaos cycles complete (" + cycle + " round(s))");
    } finally {
      if (active != null) {
        log.warn("ChaosCycleRunner cleanup: destroying active injection from cycle {}",
            cycle + 1);
        try {
          recover(run, chaos, active);
        } catch (Exception e) {
          log.warn("Chaos cycle cleanup recover failed: {}", e.getMessage());
          orchestrator.destroyQuietly(chaos, active);
        }
        run.setChaosDestroyed(true);
      }
      // Always drop inject/connect blacklists so a failed/aborted cycle cannot stick
      // workers to a denylist for the next experiment in the same JVM.
      clearJdbcBlacklist(driver);
    }
  }

  private void closePerFaultRpoIfNeeded(ExperimentRun run, LoadDriver driver, boolean insertHa,
      int cycle) throws Exception {
    if (!insertHa || !InsertHaExperimentSupport.isPerFaultRpoWindow(run.getConfig())) {
      return;
    }
    JdbcEndpointManager jdbc = jdbcOf(driver);
    if (jdbc == null) {
      return;
    }
    FaultRpoSample sample = InsertHaExperimentSupport.closeFaultRpoWindow(driver, jdbc, run,
        run.getConfig(), snapshotService, cycle);
    run.addEvent(ExperimentPhase.RECOVERING,
        "cycle " + cycle + " per-fault RPO missing=" + sample.getMissingRows()
            + " absDelta=" + sample.getAbsDelta()
            + " accounted=" + sample.getAccountedInserts());
    ExperimentStatePublisher.publish(run);
  }

  private static JdbcEndpointManager jdbcOf(LoadDriver driver) {
    if (driver instanceof JdbcFailoverAware) {
      return ((JdbcFailoverAware) driver).jdbcEndpoints();
    }
    return null;
  }

  /**
   * Run recoverCommand and record wall time until the node is verified live.
   * This is <b>not</b> business RTO (TPS); report both separately.
   */
  private void recordNodeRestart(ExperimentRun run, ChaosConfig chaos,
      ChaosInjectionResult injection, int cycle) throws Exception {
    long start = System.currentTimeMillis();
    recover(run, chaos, injection);
    long restartMs = Math.max(0L, System.currentTimeMillis() - start);
    run.addCycleNodeRestartMs(restartMs);
    long primary = run.getReport().getNodeRestartMs();
    if (primary < 0 || restartMs >= primary) {
      run.getReport().setNodeRestartMs(restartMs);
    }
    run.addEvent(ExperimentPhase.RECOVERING,
        "cycle " + cycle + " node restart duration=" + restartMs + "ms (recover→live)");
    log.info("Chaos cycle {}: node restart duration={}ms (primary/worst={})",
        cycle, restartMs, run.getReport().getNodeRestartMs());
  }

  private void recover(ExperimentRun run, ChaosConfig chaos, ChaosInjectionResult injection)
      throws Exception {
    if (ChaosScenarioCatalog.isReversible(injection.getScenario())) {
      orchestrator.destroy(chaos, injection);
      return;
    }
    List<ChaosBladeDestroyRef> refs = injection.getBladeDestroyRefs();
    if (refs == null || refs.isEmpty()) {
      throw new IllegalStateException("no injection endpoint for recoverCommand");
    }
    for (ChaosBladeDestroyRef ref : refs) {
      String cmd = resolveRecoverCommand(chaos, ref);
      if (cmd == null || cmd.trim().isEmpty()) {
        throw new IllegalStateException(
            "scenario " + injection.getScenario()
                + " is not reversible via chaosblade destroy. "
                + "Set chaos.recoverCommand (or bladeTargets[].recoverCommand) to restart the "
                + "killed process on " + ref.getEndpoint().label()
                + ". Do NOT use '|| true' — that hides failed restarts.");
      }
      if (cmd.contains("|| true") || cmd.contains("||true")) {
        log.warn("recoverCommand on {} contains '|| true' — exit code will be ignored; "
            + "liveness will still be verified after the command", ref.getEndpoint().label());
      }
      String expanded = expandRecoverPlaceholders(cmd.trim(), ref);
      try {
        runRecoverOnEndpoint(ref.getEndpoint(), expanded);
      } catch (IllegalStateException cmdFailed) {
        // Script may race / mis-detect process; if the node is already live, continue.
        try {
          waitUntilNodeLive(ref, Math.min(30, chaos.resolveRecoverVerifyTimeoutSec()));
          log.warn("recoverCommand failed on {} but node is live; continuing. Cause: {}",
              ref.getEndpoint().label(), cmdFailed.getMessage());
          run.addEvent(ExperimentPhase.RECOVERING,
              "recoverCommand failed but node live on " + ref.getEndpoint().label());
          continue;
        } catch (Exception stillDown) {
          throw cmdFailed;
        }
      }
      waitUntilNodeLive(ref, chaos.resolveRecoverVerifyTimeoutSec());
    }
  }

  private static void rememberInjectedHosts(ChaosConfig chaos, Set<String> usedHosts,
      ChaosInjectionResult active) {
    Set<String> justHit = new LinkedHashSet<String>();
    List<ChaosBladeDestroyRef> refs = active.getBladeDestroyRefs();
    if (refs != null) {
      for (ChaosBladeDestroyRef ref : refs) {
        if (ref.getEndpoint() != null) {
          String label = ref.getEndpoint().label();
          if (label != null && !label.isEmpty()) {
            usedHosts.add(label);
            justHit.add(label);
          }
        }
      }
    }
    int hostCount = distinctBladeHostCount(chaos);
    if (hostCount > 0 && usedHosts.size() >= hostCount) {
      // Full coverage this pass — keep only the hosts just injected so the next cycle still
      // avoids an immediate consecutive repeat of the same node.
      usedHosts.clear();
      usedHosts.addAll(justHit);
      log.info("Chaos cycle host-avoidance: covered all {} candidates; keeping last hit {} "
          + "to avoid consecutive repeat", hostCount, justHit);
    }
  }

  private static int distinctBladeHostCount(ChaosConfig chaos) {
    if (chaos.getBladeTargets() == null || chaos.getBladeTargets().isEmpty()) {
      return 0;
    }
    Set<String> labels = new LinkedHashSet<String>();
    for (ChaosBladeTarget target : chaos.getBladeTargets()) {
      labels.add(ChaosBladeEndpoint.merge(chaos, target).label());
    }
    return labels.size();
  }

  /** Clears client-observed endpoint blacklist after node recover (or experiment abort). */
  public static void clearJdbcBlacklist(LoadDriver driver) {
    if (driver instanceof JdbcFailoverAware) {
      JdbcEndpointManager jdbc = ((JdbcFailoverAware) driver).jdbcEndpoints();
      if (jdbc != null) {
        jdbc.clearFailures();
        log.info("JDBC failure blacklist cleared after recover");
      }
    }
  }

  /**
   * After HA kill, drop Open Total accounting for sticky sessions that landed on the
   * injected host(s). Connections remain held by workers until the next SQL error.
   */
  static void abandonJdbcHostAccounting(LoadDriver driver, ChaosInjectionResult injection) {
    JdbcEndpointManager jdbc = jdbcOf(driver);
    if (jdbc == null || injection == null) {
      return;
    }
    List<ChaosBladeDestroyRef> refs = injection.getBladeDestroyRefs();
    if (refs == null || refs.isEmpty()) {
      return;
    }
    for (ChaosBladeDestroyRef ref : refs) {
      if (ref == null || ref.getEndpoint() == null) {
        continue;
      }
      String host = ref.getEndpoint().getTargetHost();
      if (host != null && !host.trim().isEmpty()) {
        jdbc.abandonHostAccounting(host.trim());
      }
    }
  }

  private static String resolveRecoverCommand(ChaosConfig chaos, ChaosBladeDestroyRef ref) {
    if (ref.getRecoverCommand() != null && !ref.getRecoverCommand().trim().isEmpty()) {
      return ref.getRecoverCommand().trim();
    }
    return chaos.getRecoverCommand();
  }

  static String expandRecoverPlaceholders(String command, ChaosBladeDestroyRef ref) {
    ChaosBladeEndpoint ep = ref.getEndpoint();
    String host = ep.getTargetHost() != null ? ep.getTargetHost() : "";
    String processName = ep.getProcessName() != null ? ep.getProcessName() : "";
    return command
        .replace("{host}", host)
        .replace("{targetHost}", host)
        .replace("{sqlPort}", String.valueOf(ref.getSqlPort()))
        .replace("{processName}", processName);
  }

  private static void waitUntilNodeLive(ChaosBladeDestroyRef ref, int timeoutSec) throws Exception {
    ChaosBladeEndpoint endpoint = ref.getEndpoint();
    String processName = endpoint.getProcessName();
    String processCmd = ref.getProcessCmd();
    int sqlPort = ref.getSqlPort();
    int waitSec = Math.max(30, timeoutSec);
    long deadline = System.currentTimeMillis() + waitSec * 1000L;
    Exception last = null;
    while (System.currentTimeMillis() < deadline) {
      try {
        // Prefer processName: sqlPort→PID via ss often fails on vendor installs even when DB is up.
        if (processName != null && !processName.trim().isEmpty()) {
          ProcessExistenceChecker.requireProcessName(endpoint, processName);
          log.info("recover verified: processName={} running on {}", processName,
              endpoint.label());
          return;
        }
        // JVM engines (IoTDB): processCmd is reliable; sqlPort ss filters can miss IPv6-mapped binds.
        if (processCmd != null && !processCmd.trim().isEmpty()) {
          try {
            ChaosProcessPidResolver.resolveByProcessCmd(endpoint, processCmd.trim());
            log.info("recover verified: processCmd={} running on {}", processCmd.trim(),
                endpoint.label());
            return;
          } catch (Exception cmdMiss) {
            last = cmdMiss;
            // fall through to sqlPort
          }
        }
        if (sqlPort > 0) {
          ChaosProcessPidResolver.resolveBySqlPort(endpoint, sqlPort);
          log.info("recover verified: sqlPort={} listening on {}", sqlPort, endpoint.label());
          return;
        }
        if (processCmd != null && !processCmd.trim().isEmpty()) {
          throw last != null ? last
              : new IllegalStateException("processCmd not running on " + endpoint.label());
        }
        log.warn("recover: no processName/processCmd/sqlPort to verify on {}; assuming command ok",
            endpoint.label());
        return;
      } catch (Exception e) {
        last = e;
        Thread.sleep(RECOVER_VERIFY_POLL_SEC * 1000L);
      }
    }
    throw new IllegalStateException(
        "recoverCommand finished but node still down on " + endpoint.label()
            + " after " + waitSec + "s"
            + (last != null ? ": " + last.getMessage() : "")
            + ". Fix recoverCommand / raise chaos.recoverVerifyTimeoutSec. "
            + "Next inject cycle would kill another node.");
  }

  private static void runRecoverOnEndpoint(ChaosBladeEndpoint endpoint, String command)
      throws Exception {
    ChaosSshExecutor.Captured captured;
    if (endpoint.isRemote()) {
      captured = ChaosSshExecutor.runRemoteShellCaptured(endpoint, command);
    } else {
      java.io.File dir = null;
      String runDir = System.getProperty("habench.run.dir");
      if (runDir != null && !runDir.isEmpty()) {
        dir = new java.io.File(runDir);
      }
      captured = ChaosSshExecutor.runLocalShellCaptured(command, dir);
    }
    if (captured.exitCode != 0) {
      String detail = captured.output.trim();
      if (!detail.isEmpty()) {
        log.error("recoverCommand failed (exit {}) on {}: {}\n{}",
            captured.exitCode, endpoint.label(), command, detail);
      } else {
        log.error("recoverCommand failed (exit {}) on {}: {} (no remote output)",
            captured.exitCode, endpoint.label(), command);
      }
      throw new IllegalStateException(
          "recoverCommand failed (exit " + captured.exitCode + ") on " + endpoint.label()
              + ": " + command
              + (detail.isEmpty() ? "" : ("\n--- output ---\n" + detail)));
    }
    if (captured.output != null && !captured.output.trim().isEmpty()) {
      log.info("recoverCommand ok on {}: {}\n{}", endpoint.label(), command, captured.output.trim());
    } else {
      log.info("recoverCommand ok on {}: {}", endpoint.label(), command);
    }
  }

  private static String describeInjection(int cycle, ChaosInjectionResult injection) {
    StringBuilder sb = new StringBuilder("cycle ");
    sb.append(cycle).append(" fault injected");
    if (injection.getScenario() != null) {
      sb.append(" scenario=").append(injection.getScenario());
    }
    if (injection.getMessage() != null && !injection.getMessage().isEmpty()) {
      sb.append(" ").append(injection.getMessage());
    }
    if (injection.getUid() != null) {
      sb.append(" uid=").append(injection.getUid());
    }
    List<ChaosBladeDestroyRef> refs = injection.getBladeDestroyRefs();
    if (refs != null && !refs.isEmpty()) {
      sb.append(" host=").append(refs.get(0).getEndpoint().label());
    }
    return sb.toString();
  }

  private static void transition(ExperimentRun run, ExperimentPhase phase, String message) {
    run.setPhase(phase);
    run.addEvent(phase, message);
    ExperimentStatePublisher.publish(run);
    log.info("Experiment '{}' -> {} ({})", run.getExperimentId(), phase, message);
  }

  private static boolean pastDeadline(long deadlineMs) {
    return deadlineMs > 0 && System.currentTimeMillis() >= deadlineMs;
  }

  private static void sleepSec(int sec) throws InterruptedException {
    if (sec > 0) {
      Thread.sleep(sec * 1000L);
    }
  }

  /**
   * After RTO is observed, keep the fault until {@code faultDurationSec} since inject (or
   * deadline). Recover immediately when duration is {@code 0} or already elapsed.
   */
  private void holdFaultBeforeRecover(ExperimentRun run, long injectTs, int faultDurationSec,
      long deadlineMs, int cycle) throws InterruptedException {
    if (faultDurationSec <= 0 || injectTs <= 0) {
      return;
    }
    long holdUntil = injectTs + faultDurationSec * 1000L;
    if (deadlineMs > 0 && holdUntil > deadlineMs) {
      holdUntil = deadlineMs;
    }
    long remainMs = holdUntil - System.currentTimeMillis();
    if (remainMs <= 0) {
      log.info("Chaos cycle {}: fault hold already elapsed ({}s since inject)", cycle,
          faultDurationSec);
      return;
    }
    long remainSec = (remainMs + 999L) / 1000L;
    transition(run, ExperimentPhase.RECOVERING,
        "cycle " + cycle + ": holding fault " + remainSec + "s more (total "
            + faultDurationSec + "s down) before recover");
    log.info("Chaos cycle {}: holding fault {}s more before recover (faultDurationSec={})",
        cycle, remainSec, faultDurationSec);
    while (System.currentTimeMillis() < holdUntil) {
      if (pastDeadline(deadlineMs)) {
        break;
      }
      long slice = Math.min(5_000L, holdUntil - System.currentTimeMillis());
      if (slice <= 0) {
        break;
      }
      Thread.sleep(slice);
    }
  }
}
