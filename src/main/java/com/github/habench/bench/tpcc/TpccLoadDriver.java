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

package com.github.habench.bench.tpcc;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.bench.spi.DriverStatus;
import com.github.habench.bench.spi.HaQuiesceable;
import com.github.habench.bench.spi.JdbcFailoverAware;
import com.github.habench.bench.spi.LoadContext;
import com.github.habench.bench.spi.LoadDriver;
import com.github.habench.bench.util.JdbcConnectionResolver;
import com.github.habench.bench.util.JdbcEndpointManager;
import com.github.habench.bench.util.PropertiesFileResolver;

public class TpccLoadDriver implements LoadDriver, HaQuiesceable, JdbcFailoverAware {
  private static final Logger log = LogManager.getLogger(TpccLoadDriver.class);

  private volatile DriverStatus status =
      new DriverStatus("tpcc", DriverStatus.Phase.IDLE, "ready");
  private volatile Thread driverThread;
  private volatile JdbcEndpointManager jdbcEndpoints;

  @Override
  public String id() {
    return "tpcc";
  }

  @Override
  public void prepare(LoadContext ctx) throws Exception {
    status = new DriverStatus(id(), DriverStatus.Phase.PREPARING,
        "ensure TPC-C schema/data exist before experiment");
    TpccRuntime.resetForRun();
    if (ctx.getExperiment() != null && ctx.getExperiment().getDriver() != null
        && ctx.getExperiment().getDriver().isPrepareSchema()) {
      boolean force = ctx.getExperiment().getDriver().isRecreateSchema();
      TpccSchemaBootstrap.prepareIfNeeded(ctx.getPropertiesFile(), force);
    }
    log.info("TpccLoadDriver prepare: schema/data must already be loaded for propertiesFile={}",
        ctx.getPropertiesFile());
  }

  @Override
  public void start(LoadContext ctx) throws Exception {
    if (driverThread != null && driverThread.isAlive()) {
      throw new IllegalStateException("jTPCC driver already running");
    }
    // LoadData (same JVM) leaves the master RNG initialized; clear before run.
    jTPCCRandom.resetGlobal();
    TpccRuntime.resetForRun();
    String prop = PropertiesFileResolver.resolve(ctx.getPropertiesFile());
    System.setProperty("prop", prop);

    // Always bind the orchestrator JDBC manager (YAML multi-endpoint or props fallback).
    // Without this, AppGeneric falls back to Hikari on props.conn and sticks to a killed host.
    if (ctx.getExperiment() != null) {
      JdbcEndpointManager mgr = JdbcConnectionResolver.resolveManager(ctx.getExperiment());
      this.jdbcEndpoints = mgr;
      TpccJdbcRuntime.bind(mgr);
      com.github.habench.bench.util.JdbcEndpointPoolMetrics.bind(mgr);
      log.info("TpccLoadDriver HA JDBC endpoints={} strategy={}",
          mgr.getEndpoints().size(), mgr.getStrategy());
    } else {
      this.jdbcEndpoints = null;
      TpccJdbcRuntime.clear();
      com.github.habench.bench.util.JdbcEndpointPoolMetrics.clear();
    }

    status = new DriverStatus(id(), DriverStatus.Phase.RUNNING, "jTPCC starting");
    log.info("TpccLoadDriver starting jTPCC with prop={}", System.getProperty("prop"));
    driverThread = new Thread(new Runnable() {
      @Override
      public void run() {
        try {
          new jTPCC();
          status = new DriverStatus(id(), DriverStatus.Phase.STOPPED, "jTPCC finished");
        } catch (Exception e) {
          log.error("jTPCC driver failed: {}", e.getMessage());
          status = new DriverStatus(id(), DriverStatus.Phase.FAILED,
              "jTPCC failed: " + e.getMessage());
        }
      }
    }, "tpcc-load-driver");
    driverThread.setDaemon(true);
    driverThread.start();
  }

  @Override
  public void stop() {
    if (driverThread == null || !driverThread.isAlive()) {
      status = new DriverStatus(id(), DriverStatus.Phase.STOPPED, "jTPCC not running");
      TpccJdbcRuntime.clear();
      com.github.habench.bench.util.JdbcEndpointPoolMetrics.clear();
      jdbcEndpoints = null;
      return;
    }
    log.info("TpccLoadDriver requesting jTPCC shutdown");
    TpccRuntime.paused = false;
    jTPCC active = TpccRuntime.getActive();
    if (active != null && active.systemUnderTest != null) {
      active.systemUnderTest.beginShutdown();
    }
    jTPCC.requestShutdown();
    try {
      driverThread.join(60000L);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      log.warn("Interrupted while waiting for jTPCC shutdown");
    }
    if (driverThread.isAlive()) {
      log.warn("jTPCC still running after shutdown wait; interrupting driver thread");
      driverThread.interrupt();
      try {
        driverThread.join(10000L);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
    driverThread = null;
    TpccJdbcRuntime.clear();
    com.github.habench.bench.util.JdbcEndpointPoolMetrics.clear();
    jdbcEndpoints = null;
    status = new DriverStatus(id(), DriverStatus.Phase.STOPPED, "jTPCC stopped");
  }

  @Override
  public void quiesce(int drainTimeoutMs) throws Exception {
    TpccRuntime.paused = true;
    int timeout = Math.max(1000, drainTimeoutMs);
    long deadline = System.currentTimeMillis() + timeout;
    boolean idle = TpccRuntime.awaitIdle(deadline);
    if (!idle) {
      jTPCC active = TpccRuntime.getActive();
      int q = active != null && active.systemUnderTest != null
          ? active.systemUnderTest.queueDepth() : -1;
      int inflight = active != null && active.systemUnderTest != null
          ? active.systemUnderTest.inFlightCount() : -1;
      // Best-effort: do not abort the experiment when drain is incomplete (e.g. after a kill).
      log.warn("TpccLoadDriver quiesce drain incomplete after {}ms (queue={} inFlight={})",
          timeout, q, inflight);
    } else {
      log.info("TpccLoadDriver quiesced (paused monkeys, SUT idle)");
    }
  }

  @Override
  public void resume() {
    TpccRuntime.paused = false;
    log.info("TpccLoadDriver resumed after quiesce");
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
    TpccJdbcRuntime.requestSoftReconnect();
    log.info("TpccLoadDriver soft-reconnect requested for SUT threads");
  }
}
