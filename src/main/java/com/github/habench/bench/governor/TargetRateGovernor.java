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

import com.github.habench.bench.tpcc.jTPCC;
import com.github.habench.metric.TpccMetrics;
import com.github.habench.control.experiment.GovernorConfig;
import com.github.habench.bench.spi.LoadGovernor;

/**
 * Throttles toward a configured target TPS by adjusting think time.
 */
public class TargetRateGovernor implements LoadGovernor {
  private static final Logger log = LogManager.getLogger(TargetRateGovernor.class);

  private final GovernorConfig config;
  private volatile boolean running;
  private Thread thread;

  public TargetRateGovernor(GovernorConfig config) {
    this.config = config;
  }

  @Override
  public String name() {
    return "target-rate";
  }

  @Override
  public void start() {
    if (config.getTargetTps() <= 0 || running) {
      return;
    }
    running = true;
    thread = new Thread(this, "habench-governor-tps");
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
    log.info("TargetRateGovernor started, targetTPS={}", config.getTargetTps());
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
    log.info("TargetRateGovernor stopped");
  }

  private void adjustOnce() {
    double tps = TpccMetrics.snapshot().get("tps") instanceof Number
        ? ((Number) TpccMetrics.snapshot().get("tps")).doubleValue()
        : 0.0;
    double target = config.getTargetTps();
    double mult = jTPCC.thinkTimeMultiplier;

    if (tps > target * 1.05) {
      mult *= 1.04;
    } else if (tps > 0 && tps < target * 0.95) {
      mult *= 0.97;
    }

    mult = Math.max(config.getMinThinkMultiplier(), Math.min(config.getMaxThinkMultiplier(), mult));
    if (Math.abs(mult - jTPCC.thinkTimeMultiplier) > 0.001) {
      log.info("TargetRateGovernor TPS={} target={} thinkTimeMultiplier {} -> {}",
          String.format("%.1f", tps), target, jTPCC.thinkTimeMultiplier, mult);
      jTPCC.thinkTimeMultiplier = mult;
    }
  }
}
