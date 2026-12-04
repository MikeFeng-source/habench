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

package com.github.habench.control.ha;

import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.bench.spi.HaQuiesceable;
import com.github.habench.bench.spi.LoadDriver;
import com.github.habench.bench.sysbench.SysbenchMixHelper;
import com.github.habench.bench.util.DriverMetricsBridge;
import com.github.habench.bench.util.JdbcEndpointManager;
import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.control.experiment.PhaseConfig;
import com.github.habench.control.experiment.SysbenchConfig;
import com.github.habench.control.orchestrator.ExperimentRun;
import com.github.habench.control.verify.DataSnapshot;
import com.github.habench.control.verify.FaultRpoSample;
import com.github.habench.control.verify.HaInsertAccounting;
import com.github.habench.control.verify.SnapshotService;

public final class InsertHaExperimentSupport {
  private static final Logger log = LogManager.getLogger(InsertHaExperimentSupport.class);

  private InsertHaExperimentSupport() {}

  /**
   * Accounting-HA: {@code post_rows ≈ baseline_rows + accounted_inserts}.
   * Auto-on for Sysbench insert-only and TSBS when snapshot+verify enabled;
   * TPC-C requires {@code verify.accountingHa: true} (see {@link com.github.habench.bench.tpcc.TpccAccounting}).
   * Or force any driver with {@code verify.accountingHa: true}.
   */
  public static boolean isActive(ExperimentConfig config) {
    if (config == null || !config.getVerify().isEnabled() || !config.getSnapshot().isEnabled()) {
      return false;
    }
    if (config.getVerify().isAccountingHa()) {
      return true;
    }
    if (DriverMetricsBridge.isSysbench(config)) {
      SysbenchConfig sysbench = config.getDriver() != null ? config.getDriver().getSysbench() : null;
      return SysbenchMixHelper.isInsertOnly(sysbench);
    }
    return DriverMetricsBridge.isTsbs(config);
  }

  /**
   * Finite write burst (one-shot TSBS file ingest): baseline + accounting must start
   * before load, not mid-steady after the file may already be fully ingested.
   * Sustained {@code tsbs.loopData=true} is continuous load (like sysbench), not a burst.
   */
  public static boolean isWriteBurstDriver(ExperimentConfig config) {
    if (!DriverMetricsBridge.isTsbs(config)) {
      return false;
    }
    com.github.habench.control.experiment.TsbsConfig tsbs =
        config.getDriver() != null ? config.getDriver().getTsbs() : null;
    return tsbs == null || !tsbs.isLoopData();
  }

  /** Whether RPO uses a short per-inject window (default) instead of full-run accounting. */
  public static boolean isPerFaultRpoWindow(ExperimentConfig config) {
    return config != null && config.getVerify() != null && config.getVerify().isPerFaultRpoWindow();
  }

  /** Quiesce, capture baseline row counts, reset insert accounting, resume load. */
  public static void beginAccountingWindow(LoadDriver driver, JdbcEndpointManager jdbc,
      ExperimentRun run, ExperimentConfig config, SnapshotService snapshotService) throws Exception {
    int drainMs = drainMs(config.getPhases());
    log.info("Insert HA: begin full accounting window (quiesce {}ms, baseline snapshot)", drainMs);
    quiesce(driver, drainMs);
    try {
      DataSnapshot baseline = snapshotService.capture(jdbc, config.getSnapshot());
      run.setBaselineSnapshot(baseline);
      HaInsertAccounting.reset();
      log.info("Insert HA: baseline rows={}, accounting reset", baseline.getRowCounts());
    } finally {
      resume(driver);
    }
  }

  /**
   * Open a short RPO window immediately before inject: quiesce → snapshot → reset counters.
   * When {@code resumeAfter} is true (default continuous-load path), resume so workers keep
   * pressing during the fault. When false, stay paused (quiesceBeforeFault).
   */
  public static void openFaultRpoWindow(LoadDriver driver, JdbcEndpointManager jdbc,
      ExperimentRun run, ExperimentConfig config, SnapshotService snapshotService, int cycle,
      boolean resumeAfter) throws Exception {
    // Allow enough time for workers stuck in JDBC (socketTimeout often 30s).
    int drainMs = rpoDrainMs(config.getPhases());
    log.info("Insert HA: open per-fault RPO window cycle={} (quiesce {}ms resumeAfter={})",
        cycle, drainMs, resumeAfter);
    quiesce(driver, drainMs);
    try {
      DataSnapshot baseline = snapshotService.capture(jdbc, config.getSnapshot());
      run.setBaselineSnapshot(baseline);
      HaInsertAccounting.reset();
      log.info("Insert HA: fault-window baseline cycle={} rows={}", cycle, baseline.getRowCounts());
    } finally {
      if (resumeAfter) {
        resume(driver);
      }
    }
  }

  /**
   * Close per-fault RPO window after node is live: settle → quiesce → post snapshot → sample.
   */
  public static FaultRpoSample closeFaultRpoWindow(LoadDriver driver, JdbcEndpointManager jdbc,
      ExperimentRun run, ExperimentConfig config, SnapshotService snapshotService, int cycle)
      throws Exception {
    int settleSec = config.getPhases() != null ? config.getPhases().getRpoSettleSec() : 15;
    if (settleSec > 0) {
      log.info("Insert HA: RPO settle {}s before post snapshot (cycle={})", settleSec, cycle);
      Thread.sleep(settleSec * 1000L);
    }
    int drainMs = rpoDrainMs(config.getPhases());
    quiesce(driver, drainMs);
    try {
      DataSnapshot post = snapshotService.capture(jdbc, config.getSnapshot());
      run.setPostSnapshot(post);
      DataSnapshot baseline = run.getBaselineSnapshot();
      long baselineTotal = sumRows(baseline);
      long postTotal = sumRows(post);
      long accounted = HaInsertAccounting.totalInserts();
      long expected = baselineTotal + accounted;
      long missing = Math.max(0L, expected - postTotal);
      long absDelta = Math.abs(postTotal - expected);
      FaultRpoSample sample = new FaultRpoSample(cycle, baselineTotal, postTotal, accounted,
          missing, absDelta);
      run.addFaultRpoSample(sample);
      log.info(
          "Insert HA: fault-window RPO cycle={} baseline={} accounted={} post={} missing={} absDelta={}",
          cycle, baselineTotal, accounted, postTotal, missing, absDelta);
      return sample;
    } finally {
      resume(driver);
    }
  }

  private static long sumRows(DataSnapshot snap) {
    if (snap == null || snap.getRowCounts() == null) {
      return 0L;
    }
    long total = 0L;
    for (Long v : snap.getRowCounts().values()) {
      if (v != null) {
        total += v.longValue();
      }
    }
    return total;
  }

  /** Sum missing rows across per-fault samples (for reporting). */
  public static long worstMissing(List<FaultRpoSample> samples) {
    long worst = 0L;
    if (samples == null) {
      return 0L;
    }
    for (FaultRpoSample s : samples) {
      if (s != null && s.getMissingRows() > worst) {
        worst = s.getMissingRows();
      }
    }
    return worst;
  }

  public static long sumAccounted(List<FaultRpoSample> samples) {
    long total = 0L;
    if (samples == null) {
      return 0L;
    }
    for (FaultRpoSample s : samples) {
      if (s != null) {
        total += s.getAccountedInserts();
      }
    }
    return total;
  }

  public static Map<String, Long> lastAccountedByTable() {
    return HaInsertAccounting.snapshotByTable();
  }

  /**
   * Pause and drain before chaos inject when {@link PhaseConfig#isQuiesceBeforeFault()} is true.
   *
   * @return true if load was paused (caller must {@link #resume} after inject)
   */
  public static boolean quiesceBeforeFault(LoadDriver driver, ExperimentConfig config)
      throws Exception {
    if (!isQuiesceBeforeFaultEnabled(config)) {
      log.info("Insert HA: continuous load during fault (phases.quiesceBeforeFault=false)");
      return false;
    }
    int drainMs = drainMs(config.getPhases());
    log.info("Insert HA: quiesce before fault inject (drain {}ms)", drainMs);
    quiesce(driver, drainMs);
    return true;
  }

  /** Whether fault-inject path should pause/drain load (default false = keep pressing). */
  public static boolean isQuiesceBeforeFaultEnabled(ExperimentConfig config) {
    return config != null && config.getPhases() != null
        && config.getPhases().isQuiesceBeforeFault();
  }

  public static DataSnapshot captureFinalSnapshot(LoadDriver driver, JdbcEndpointManager jdbc,
      ExperimentConfig config, SnapshotService snapshotService) throws Exception {
    int drainMs = drainMs(config.getPhases());
    log.info("Insert HA: quiesce for final snapshot (drain {}ms)", drainMs);
    quiesce(driver, drainMs);
    try {
      DataSnapshot post = snapshotService.capture(jdbc, config.getSnapshot());
      log.info("Insert HA: final rows={}, accountedInserts={}", post.getRowCounts(),
          HaInsertAccounting.totalInserts());
      return post;
    } finally {
      resume(driver);
    }
  }

  public static void quiesce(LoadDriver driver, int drainTimeoutMs) throws Exception {
    if (driver instanceof HaQuiesceable) {
      ((HaQuiesceable) driver).quiesce(drainTimeoutMs);
      return;
    }
    log.debug("Load driver {} does not support quiesce", driver.id());
  }

  public static void resume(LoadDriver driver) {
    if (driver instanceof HaQuiesceable) {
      ((HaQuiesceable) driver).resume();
    }
  }

  private static int drainMs(PhaseConfig phases) {
    if (phases == null || phases.getQuiesceDrainSec() <= 0) {
      return 10_000;
    }
    return phases.getQuiesceDrainSec() * 1000;
  }

  /**
   * Drain budget for per-fault RPO snapshots. Must outlast typical JDBC {@code socketTimeout}
   * so workers stuck on a dead/slow backend can finish or error out before we snapshot.
   */
  private static int rpoDrainMs(PhaseConfig phases) {
    return Math.max(drainMs(phases), 35_000);
  }
}
