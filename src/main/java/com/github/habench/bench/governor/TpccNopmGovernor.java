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
 * Keeps NOPM per warehouse near the TPC-C fair-use limit (default 12.86 tpmC/W)
 * by adjusting {@link jTPCC#thinkTimeMultiplier}.
 */
public class TpccNopmGovernor implements LoadGovernor {
  private static final Logger log = LogManager.getLogger(TpccNopmGovernor.class);

  private final GovernorConfig config;
  private volatile boolean running;
  private Thread thread;

  public TpccNopmGovernor(GovernorConfig config) {
    this.config = config;
  }

  @Override
  public String name() {
    return "tpcc-nopm";
  }

  @Override
  public void start() {
    if (running) {
      return;
    }
    running = true;
    thread = new Thread(this, "habench-governor-nopm");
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
    log.info("TpccNopmGovernor started, limit={} tpmC/W", config.getNopmLimitPerWarehouse());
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
    log.info("TpccNopmGovernor stopped");
  }

  private void adjustOnce() {
    int warehouses = jTPCC.useWarehouses > 0 ? jTPCC.useWarehouses : 1;
    double nopm = TpccMetrics.snapshot().get("nopm") instanceof Number
        ? ((Number) TpccMetrics.snapshot().get("nopm")).doubleValue()
        : 0.0;
    double perWh = nopm / warehouses;
    double limit = config.getNopmLimitPerWarehouse();
    double mult = jTPCC.thinkTimeMultiplier;

    if (perWh > limit * 1.02) {
      mult *= 1.05;
    } else if (perWh > 0 && perWh < limit * 0.90) {
      mult *= 0.98;
    }

    mult = clamp(mult, config.getMinThinkMultiplier(), config.getMaxThinkMultiplier());
    if (Math.abs(mult - jTPCC.thinkTimeMultiplier) > 0.001) {
      log.info("TpccNopmGovernor NOPM/W={} limit={} thinkTimeMultiplier {} -> {}",
          String.format("%.1f", perWh), limit, jTPCC.thinkTimeMultiplier, mult);
      jTPCC.thinkTimeMultiplier = mult;
    }
  }

  private static double clamp(double value, double min, double max) {
    return Math.max(min, Math.min(max, value));
  }
}
