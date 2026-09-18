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

package com.github.habench.bench.sysbench;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.control.experiment.SysbenchConfig;
import com.github.habench.metric.BenchmarkMetrics;
import com.github.habench.metric.JdbcStatementMetrics;
import com.github.habench.bench.util.JdbcDriverMetrics;
import com.github.habench.bench.spi.DriverStatus;
import com.github.habench.bench.spi.HaQuiesceable;
import com.github.habench.bench.spi.JdbcFailoverAware;
import com.github.habench.bench.spi.LoadContext;
import com.github.habench.bench.spi.LoadDriver;
import com.github.habench.bench.util.JdbcConnectionResolver;
import com.github.habench.bench.util.JdbcEndpointManager;
import com.github.habench.bench.util.JdbcEndpointPoolMetrics;
import com.github.habench.control.verify.HaInsertAccounting;

public class SysbenchLoadDriver implements LoadDriver, HaQuiesceable, JdbcFailoverAware {
  private static final Logger log = LogManager.getLogger(SysbenchLoadDriver.class);

  private volatile DriverStatus status =
      new DriverStatus("sysbench", DriverStatus.Phase.IDLE, "ready");
  private final List<SysbenchWorker> workers = new ArrayList<SysbenchWorker>();
  private volatile Thread reporterThread;
  private volatile boolean running;
  private volatile long lastReportTx;
  private volatile long reportStartMs;
  private volatile boolean tpmBaselinePending = true;
  private volatile JdbcEndpointManager jdbcEndpoints;

  @Override
  public String id() {
    return "sysbench";
  }

  @Override
  public void prepare(LoadContext ctx) throws Exception {
    JdbcDriverMetrics.reset(id());
    JdbcStatementMetrics.reset();
    JdbcStatementMetrics.setImplicitTransactions(true);
    JdbcDriverMetrics.setPhase("PREPARING");
    status = new DriverStatus(id(), DriverStatus.Phase.PREPARING, "schema prepare");
    SysbenchConfig cfg = resolveConfig(ctx);
    logMix(cfg);
    // Apply governor early so snapshot test_kind is correct during PREPARING.
    double prepareTargetTps = 0;
    if (ctx.getExperiment() != null && ctx.getExperiment().getGovernor() != null
        && ctx.getExperiment().getGovernor().isEnabled()) {
      prepareTargetTps = ctx.getExperiment().getGovernor().getTargetTps();
    }
    SysbenchRuntime.resetForRun(prepareTargetTps, Math.max(1, cfg.getThreads()));
    JdbcEndpointManager jdbc = JdbcConnectionResolver.resolveManager(ctx.getExperiment());
    log.info("SysbenchLoadDriver prepare tables={} tableSize={}", cfg.getTables(), cfg.getTableSize());
    SysbenchSchema.prepare(jdbc, cfg);
    SysbenchRuntime.resetInsertIds();
    HaInsertAccounting.reset();
    status = new DriverStatus(id(), DriverStatus.Phase.IDLE, "schema ready");
    JdbcDriverMetrics.setPhase("READY");
  }

  @Override
  public void start(LoadContext ctx) throws Exception {
    if (running) {
      throw new IllegalStateException("sysbench driver already running");
    }
    SysbenchConfig cfg = resolveConfig(ctx);
    logMix(cfg);
    JdbcEndpointManager jdbc = JdbcConnectionResolver.resolveManager(ctx.getExperiment());
    this.jdbcEndpoints = jdbc;
    JdbcEndpointPoolMetrics.bind(jdbc);
    int threads = Math.max(1, cfg.getThreads());
    BenchmarkMetrics.setMode(BenchmarkMetrics.Mode.SYSBENCH);
    JdbcDriverMetrics.reset(id());
    JdbcStatementMetrics.reset();
    JdbcStatementMetrics.setImplicitTransactions(true);
    JdbcDriverMetrics.setPhase("RUNNING");
    JdbcDriverMetrics.setWorkerThreads(threads);
    double targetTps = 0;
    if (ctx.getExperiment() != null && ctx.getExperiment().getGovernor() != null
        && ctx.getExperiment().getGovernor().isEnabled()) {
      targetTps = ctx.getExperiment().getGovernor().getTargetTps();
    }
    SysbenchRuntime.resetForRun(targetTps, threads);
    String rateMode = SysbenchRuntime.isRatePacingEnabled() ? "limited" : "unlimited";
    workers.clear();
    for (int i = 0; i < threads; i++) {
      SysbenchWorker worker = new SysbenchWorker(i + 1, cfg, jdbc);
      workers.add(worker);
      Thread t = new Thread(worker, "sysbench-worker-" + (i + 1));
      t.setDaemon(true);
      t.start();
    }
    running = true;
    lastReportTx = 0;
    reportStartMs = System.currentTimeMillis();
    tpmBaselinePending = true;
    reporterThread = new Thread(new Runnable() {
      @Override
      public void run() {
        reportLoop(cfg.getReportIntervalSec());
      }
    }, "sysbench-reporter");
    reporterThread.setDaemon(true);
    reporterThread.start();
    status = new DriverStatus(id(), DriverStatus.Phase.RUNNING, "sysbench running");
    log.info("SysbenchLoadDriver started rateMode={} targetTps={} threads={}",
        rateMode, targetTps, threads);
  }

  @Override
  public void stop() {
    running = false;
    for (SysbenchWorker worker : workers) {
      worker.shutdown();
    }
    if (reporterThread != null) {
      reporterThread.interrupt();
      try {
        reporterThread.join(5000L);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      reporterThread = null;
    }
    workers.clear();
    jdbcEndpoints = null;
    JdbcEndpointPoolMetrics.clear();
    JdbcDriverMetrics.setPhase("STOPPED");
    BenchmarkMetrics.setMode(BenchmarkMetrics.Mode.NONE);
    status = new DriverStatus(id(), DriverStatus.Phase.STOPPED, "sysbench stopped");
    log.info("SysbenchLoadDriver stopped");
  }

  @Override
  public DriverStatus status() {
    return status;
  }

  @Override
  public JdbcEndpointManager jdbcEndpoints() {
    return jdbcEndpoints;
  }

  @Override
  public void softReconnectWorkers() {
    if (!running || workers.isEmpty()) {
      return;
    }
    for (SysbenchWorker worker : workers) {
      worker.requestReconnect();
    }
    log.info("SysbenchLoadDriver soft-reconnect requested for {} workers", workers.size());
  }

  @Override
  public void quiesce(int drainTimeoutMs) throws Exception {
    if (!running || workers.isEmpty()) {
      return;
    }
    for (SysbenchWorker worker : workers) {
      worker.pause();
    }
    long deadline = System.currentTimeMillis() + Math.max(1000, drainTimeoutMs);
    while (System.currentTimeMillis() < deadline) {
      boolean allIdle = true;
      int busy = 0;
      for (SysbenchWorker worker : workers) {
        if (!worker.isIdle()) {
          allIdle = false;
          busy++;
        }
      }
      if (allIdle) {
        log.info("SysbenchLoadDriver quiesced, workers idle");
        return;
      }
      Thread.sleep(10L);
    }
    // Match TPC-C: do not abort HA after recover when workers are stuck in JDBC
    // (e.g. socketTimeout). Snapshot still proceeds; RPO may be slightly noisier.
    int busy = 0;
    for (SysbenchWorker worker : workers) {
      if (!worker.isIdle()) {
        busy++;
      }
    }
    log.warn("SysbenchLoadDriver quiesce drain incomplete after {}ms ({} worker(s) still in-flight); continuing",
        drainTimeoutMs, busy);
  }

  @Override
  public void resume() {
    for (SysbenchWorker worker : workers) {
      worker.resume();
    }
    log.info("SysbenchLoadDriver resumed after quiesce");
  }

  private void reportLoop(int intervalSec) {
    int interval = Math.max(1, intervalSec);
    while (running) {
      try {
        Thread.sleep(interval * 1000L);
        publishTpm();
      } catch (InterruptedException e) {
        if (!running) {
          break;
        }
      }
    }
    publishTpm();
  }

  private void publishTpm() {
    long now = System.currentTimeMillis();
    long tx = JdbcDriverMetrics.snapshot().get("total_transactions") instanceof Number
        ? ((Number) JdbcDriverMetrics.snapshot().get("total_transactions")).longValue()
        : 0L;
    if (tpmBaselinePending) {
      lastReportTx = tx;
      reportStartMs = now;
      tpmBaselinePending = false;
      JdbcDriverMetrics.updateTps(0);
      log.info("SysbenchLoadDriver TPM baseline set, totalTx={}", tx);
      return;
    }
    long elapsedMs = Math.max(1L, now - reportStartMs);
    long delta = Math.max(0L, tx - lastReportTx);
    double tps = delta * 1000.0 / elapsedMs;
    JdbcDriverMetrics.updateTps(tps);
    lastReportTx = tx;
    reportStartMs = now;
    log.info("SysbenchLoadDriver TPS={} totalTx={}", String.format("%.1f", tps), tx);
  }

  private static SysbenchConfig resolveConfig(LoadContext ctx) {
    if (ctx.getExperiment() != null && ctx.getExperiment().getDriver() != null
        && ctx.getExperiment().getDriver().getSysbench() != null) {
      return ctx.getExperiment().getDriver().getSysbench();
    }
    return new SysbenchConfig();
  }

  private static void logMix(SysbenchConfig cfg) {
    com.github.habench.control.experiment.SysbenchMixConfig mix =
        cfg.getMix() != null ? cfg.getMix()
            : new com.github.habench.control.experiment.SysbenchMixConfig();
    log.info(
        "Sysbench mix weights: point_select={} simple_range={} sum_range={} order_range={} "
            + "distinct_range={} index_update={} non_index_update={} delete={} insert={}",
        mix.getPointSelect(), mix.getSimpleRange(), mix.getSumRange(), mix.getOrderRange(),
        mix.getDistinctRange(), mix.getIndexUpdate(), mix.getNonIndexUpdate(), mix.getDelete(),
        mix.getInsert());
  }
}
