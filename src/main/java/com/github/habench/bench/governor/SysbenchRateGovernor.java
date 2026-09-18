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

package com.github.habench.bench.governor;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.control.experiment.GovernorConfig;
import com.github.habench.bench.util.JdbcDriverMetrics;
import com.github.habench.bench.spi.LoadGovernor;
import com.github.habench.bench.sysbench.SysbenchRuntime;

public class SysbenchRateGovernor implements LoadGovernor {
  private static final Logger log = LogManager.getLogger(SysbenchRateGovernor.class);

  private final GovernorConfig config;
  private volatile boolean running;
  private Thread thread;

  public SysbenchRateGovernor(GovernorConfig config) {
    this.config = config;
  }

  @Override
  public String name() {
    return "sysbench-rate";
  }

  @Override
  public void start() {
    if (config.getTargetTps() <= 0 || running) {
      return;
    }
    running = true;
    thread = new Thread(this, "habench-governor-sysbench");
    thread.setDaemon(true);
    thread.start();
  }

  @Override
  public void stop() {
    running = false;
    if (thread != null) {
      thread.interrupt();
      try {
        thread.join(3000);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      thread = null;
    }
  }

  @Override
  public boolean isRunning() {
    return running;
  }

  @Override
  public void run() {
    log.info("SysbenchRateGovernor started, targetTPS={}", config.getTargetTps());
    while (running) {
      try {
        adjustOnce();
        Thread.sleep(config.getAdjustIntervalSec() * 1000L);
      } catch (InterruptedException e) {
        if (!running) {
          break;
        }
      }
    }
    log.info("SysbenchRateGovernor stopped");
  }

  private void adjustOnce() {
    double tps = JdbcDriverMetrics.snapshot().get("tps") instanceof Number
        ? ((Number) JdbcDriverMetrics.snapshot().get("tps")).doubleValue()
        : 0.0;
    double targetTps = config.getTargetTps();
    double mult = SysbenchRuntime.thinkTimeMultiplier;
    if (!SysbenchRuntime.isRatePacingEnabled()) {
      if (tps > targetTps * 1.03) {
        mult *= 1.02;
      } else if (tps > 0 && tps < targetTps * 0.97) {
        mult *= 0.98;
      }
    } else {
      double ratio = tps > 0 ? tps / targetTps : 1.0;
      if (ratio > 1.02) {
        mult = Math.min(config.getMaxThinkMultiplier(), mult * 1.01);
      } else if (ratio < 0.98) {
        mult = Math.max(config.getMinThinkMultiplier(), mult * 0.99);
      }
    }
    mult = Math.max(config.getMinThinkMultiplier(), Math.min(config.getMaxThinkMultiplier(), mult));
    if (Math.abs(mult - SysbenchRuntime.thinkTimeMultiplier) > 0.001) {
      log.info("SysbenchRateGovernor TPS={} targetTPS={} thinkTimeMultiplier {} -> {}",
          String.format("%.1f", tps), targetTps, SysbenchRuntime.thinkTimeMultiplier, mult);
      SysbenchRuntime.thinkTimeMultiplier = mult;
    }
  }
}
