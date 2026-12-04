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

package com.github.habench.bench.tsbs;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.bench.spi.DriverStatus;
import com.github.habench.bench.spi.HaQuiesceable;
import com.github.habench.bench.spi.JdbcFailoverAware;
import com.github.habench.bench.spi.LoadContext;
import com.github.habench.bench.spi.LoadDriver;
import com.github.habench.bench.tsbs.load.TsbsStopSignal;
import com.github.habench.bench.util.JdbcConnectionResolver;
import com.github.habench.bench.util.JdbcEndpointManager;
import com.github.habench.control.experiment.TsbsConfig;
import com.github.habench.metric.BenchmarkMetrics;
import com.github.habench.metric.JdbcStatementMetrics;
import com.github.habench.metric.TsbsMetrics;

import java.io.File;
import java.util.concurrent.atomic.AtomicReference;

/**
 * TSBS load driver using in-process Java generate/load (ported from tsbs Go targets).
 *
 * <p>Supports {@code postgresql} (default), {@code TDengine}, and {@code kaiwudb2.0} JDBC write
 * paths (cpu-only), optional smoke query phase, and rate pacing via {@link TsbsRuntime}.
 */
public class TsbsLoadDriver implements LoadDriver, HaQuiesceable, JdbcFailoverAware {
  private static final Logger log = LogManager.getLogger(TsbsLoadDriver.class);

  private volatile DriverStatus status =
      new DriverStatus("tsbs", DriverStatus.Phase.IDLE, "ready");
  private volatile boolean running;
  private volatile Thread workerThread;
  private volatile JdbcEndpointManager jdbcEndpoints;
  private final AtomicReference<File> dataFilePath = new AtomicReference<File>();

  @Override
  public String id() {
    return "tsbs";
  }

  @Override
  public void prepare(LoadContext ctx) throws Exception {
    TsbsConfig cfg = resolveConfig(ctx);
    TsbsTarget.parse(cfg.getTarget());
    TsbsMetrics.reset(cfg.getWorkers());
    JdbcStatementMetrics.reset();
    JdbcStatementMetrics.setImplicitTransactions(true);
    double prepareTarget = 0;
    if (ctx.getExperiment() != null && ctx.getExperiment().getGovernor() != null
        && ctx.getExperiment().getGovernor().isEnabled()) {
      prepareTarget = ctx.getExperiment().getGovernor().getTargetTps();
    }
    TsbsRuntime.resetForRun(prepareTarget, Math.max(1, cfg.getWorkers()));
    TsbsMetrics.setPhase("PREPARING");
    BenchmarkMetrics.setMode(BenchmarkMetrics.Mode.TSBS);
    status = new DriverStatus(id(), DriverStatus.Phase.PREPARING, "tsbs prepare");

    File dataPath = TsbsEngine.resolveDataFile(cfg);
    if (cfg.isGenerateData() || !dataPath.isFile()) {
      TsbsMetrics.setPhase("GENERATING");
      status = new DriverStatus(id(), DriverStatus.Phase.PREPARING, "generating tsbs data");
      TsbsEngine.generateIfNeeded(ctx, cfg, dataPath);
    }
    if (!dataPath.isFile()) {
      throw new IllegalStateException("TSBS data file not found: " + dataPath.getAbsolutePath());
    }
    dataFilePath.set(dataPath);

    TsbsMetrics.setPhase("READY");
    status = new DriverStatus(id(), DriverStatus.Phase.IDLE, "tsbs ready");
    log.info("TsbsLoadDriver prepare complete dataFile={} runQueries={}",
        dataPath.getAbsolutePath(), cfg.isRunQueries());
  }

  @Override
  public void start(LoadContext ctx) throws Exception {
    if (running) {
      throw new IllegalStateException("tsbs driver already running");
    }
    final TsbsConfig cfg = resolveConfig(ctx);
    final File dataPath = dataFilePath.get();
    if (dataPath == null || !dataPath.isFile()) {
      throw new IllegalStateException("TSBS data file missing; call prepare() first");
    }
    running = true;
    BenchmarkMetrics.setMode(BenchmarkMetrics.Mode.TSBS);
    JdbcStatementMetrics.reset();
    JdbcStatementMetrics.setImplicitTransactions(true);
    double targetRowsPerSec = 0;
    if (ctx.getExperiment() != null && ctx.getExperiment().getGovernor() != null
        && ctx.getExperiment().getGovernor().isEnabled()) {
      targetRowsPerSec = ctx.getExperiment().getGovernor().getTargetTps();
    }
    TsbsRuntime.resetForRun(targetRowsPerSec, Math.max(1, cfg.getWorkers()));
    TsbsMetrics.setPhase("LOADING");
    status = new DriverStatus(id(), DriverStatus.Phase.RUNNING, "tsbs loading");
    jdbcEndpoints = JdbcConnectionResolver.resolveManager(ctx.getExperiment());
    com.github.habench.bench.util.JdbcEndpointPoolMetrics.bind(jdbcEndpoints);

    workerThread = new Thread(new Runnable() {
      @Override
      public void run() {
        try {
          TsbsEngine.load(ctx, cfg, dataPath, new TsbsStopSignal() {
            @Override
            public boolean running() {
              return running;
            }
          });
          if (cfg.isRunQueries() && running) {
            status = new DriverStatus(id(), DriverStatus.Phase.RUNNING, "tsbs querying");
            JdbcEndpointManager jdbc = JdbcConnectionResolver.resolveManager(ctx.getExperiment());
            TsbsQueryRunner.run(cfg, jdbc);
          }
          TsbsMetrics.setPhase("DONE");
          status = new DriverStatus(id(), DriverStatus.Phase.STOPPED, "tsbs completed");
        } catch (Exception e) {
          log.error("TsbsLoadDriver failed: {}", e.getMessage(), e);
          TsbsMetrics.setPhase("FAILED");
          TsbsMetrics.setMessage(e.getMessage());
          status = new DriverStatus(id(), DriverStatus.Phase.STOPPED, "failed: " + e.getMessage());
        } finally {
          running = false;
        }
      }
    }, "tsbs-driver");
    workerThread.setDaemon(true);
    workerThread.start();
    String rateMode = TsbsRuntime.isRatePacingEnabled() ? "limited" : "unlimited";
    log.info("TsbsLoadDriver started rateMode={} targetRowsPerSec={} workers={} target={} loopData={}",
        rateMode, targetRowsPerSec, cfg.getWorkers(), cfg.getTarget(), cfg.isLoopData());
  }

  @Override
  public void stop() {
    running = false;
    TsbsRuntime.paused = false;
    if (workerThread != null) {
      try {
        workerThread.join(5000);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
    TsbsMetrics.setPhase("STOPPED");
    status = new DriverStatus(id(), DriverStatus.Phase.STOPPED, "tsbs stopped");
    BenchmarkMetrics.setMode(BenchmarkMetrics.Mode.NONE);
    com.github.habench.bench.util.JdbcEndpointPoolMetrics.clear();
    jdbcEndpoints = null;
    log.info("TsbsLoadDriver stopped");
  }

  @Override
  public JdbcEndpointManager jdbcEndpoints() {
    return jdbcEndpoints;
  }

  @Override
  public void softReconnectWorkers() {
    if (!running) {
      return;
    }
    TsbsRuntime.requestReconnect();
    log.info("TsbsLoadDriver soft-reconnect requested for tsbs load thread");
  }

  @Override
  public void quiesce(int drainTimeoutMs) throws Exception {
    TsbsRuntime.paused = true;
    long deadline = System.currentTimeMillis() + Math.max(0, drainTimeoutMs);
    while (System.currentTimeMillis() < deadline) {
      Thread.sleep(50L);
    }
    log.info("TsbsLoadDriver quiesced (paused pacing)");
  }

  @Override
  public void resume() {
    TsbsRuntime.paused = false;
    log.info("TsbsLoadDriver resumed after quiesce");
  }

  @Override
  public DriverStatus status() {
    return status;
  }

  private static TsbsConfig resolveConfig(LoadContext ctx) {
    if (ctx.getExperiment() == null || ctx.getExperiment().getDriver() == null
        || ctx.getExperiment().getDriver().getTsbs() == null) {
      return new TsbsConfig();
    }
    return ctx.getExperiment().getDriver().getTsbs();
  }
}
