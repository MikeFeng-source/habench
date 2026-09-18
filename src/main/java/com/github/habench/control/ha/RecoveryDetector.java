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

import java.util.ArrayList;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.bench.util.DriverMetricsBridge;
import com.github.habench.control.experiment.ChaosConfig;
import com.github.habench.control.experiment.PhaseConfig;

/**
 * Detects when benchmark TPS recovers after a fault injection.
 *
 * <p>RTO is measured per fault as {@code recoveredTs - injectTs}:
 * <ul>
 *   <li>If smoothed TPS never falls below {@code steady × degradeTpmRatio} within
 *       {@code degradeDetectTimeoutSec}, RTO is {@code 0} (no business impact observed).</li>
 *   <li>Otherwise RTO ends when TPS has stayed ≥ {@code steady × recoveryTpmRatio} for
 *       {@code recoveryStableSec}.</li>
 * </ul>
 */
public final class RecoveryDetector {
  private static final Logger log = LogManager.getLogger(RecoveryDetector.class);

  /** Polling interval (milliseconds). */
  private static final long POLL_MS = 2_000L;

  /**
   * Sliding window size (number of samples).
   * At 2 s polling, 7 samples ≈ last 14 s of TPS.
   */
  private static final int WINDOW_SIZE = 7;

  public RecoveryResult awaitRecovery(double steadyTps, PhaseConfig phases, ChaosConfig chaos,
      long injectTs) throws InterruptedException {
    if (isSyntheticRecovery(chaos)) {
      log.info("RecoveryDetector {}: synthetic recovery (no TPS degradation expected)",
          chaos.getMode());
      return new RecoveryResult(true, -1L, injectTs, chaos.getMode() + " synthetic recovery");
    }

    long now0 = System.currentTimeMillis();
    long inject = injectTs > 0 ? injectTs : now0;
    long deadline = now0 + Math.max(1, phases.getRecoveryTimeoutSec()) * 1000L;
    long degradeDeadline = inject + Math.max(1, phases.getDegradeDetectTimeoutSec()) * 1000L;
    long degradedTs = -1;
    long recoveryStableStart = -1;
    boolean sawDegraded = false;
    double lastRawTps = 0.0;
    double lastSmoothTps = 0.0;

    SlidingWindow window = new SlidingWindow(WINDOW_SIZE);

    while (System.currentTimeMillis() < deadline) {
      double rawTps = currentTps();
      long now = System.currentTimeMillis();
      window.add(rawTps);
      double smoothTps = window.average();
      lastRawTps = rawTps;
      lastSmoothTps = smoothTps;

      if (!sawDegraded && steadyTps > 0 && smoothTps < steadyTps * phases.getDegradeTpmRatio()) {
        sawDegraded = true;
        degradedTs = now;
        log.info("RecoveryDetector degraded (smoothed tps={}, raw={}) steady={}",
            smoothTps, rawTps, steadyTps);
      }

      if (!sawDegraded && now >= degradeDeadline) {
        log.info("RecoveryDetector no TPS degradation within {}s (smoothed tps={}, steady={})",
            phases.getDegradeDetectTimeoutSec(), smoothTps, steadyTps);
        return new RecoveryResult(true, -1L, inject,
            "no TPS degradation within degradeDetectTimeoutSec");
      }

      if (sawDegraded && steadyTps > 0 && smoothTps >= steadyTps * phases.getRecoveryTpmRatio()) {
        if (recoveryStableStart < 0) {
          recoveryStableStart = now;
          log.info("RecoveryDetector recovery stable start (smoothed tps={}, raw={})",
              smoothTps, rawTps);
        } else if (now - recoveryStableStart >= phases.getRecoveryStableSec() * 1000L) {
          long recoveredTs = now;
          log.info("RecoveryDetector recovered (smoothed tps={}, raw={}) stable for {}s rtoMs={}",
              smoothTps, rawTps, phases.getRecoveryStableSec(),
              computeRtoMs(inject, degradedTs, recoveredTs));
          return new RecoveryResult(true, degradedTs, recoveredTs, "TPS recovered to steady band");
        }
      } else if (sawDegraded) {
        recoveryStableStart = -1;
      }

      Thread.sleep(POLL_MS);

      if (Thread.currentThread().isInterrupted()) {
        throw new InterruptedException("recovery detection cancelled");
      }
    }

    return new RecoveryResult(false, degradedTs, -1L,
        sawDegraded
            ? String.format(
                "recovery timeout (last smoothed=%.1f raw=%.1f need>=%.1f steady=%.1f ratio=%.2f)",
                lastSmoothTps, lastRawTps, steadyTps * phases.getRecoveryTpmRatio(), steadyTps,
                phases.getRecoveryTpmRatio())
            : "degrade/recovery timeout");
  }

  /**
   * Primary RTO: inject → confirmed recovery. No observed degrade ⇒ 0.
   */
  public static long computeRtoMs(long injectTs, long degradedTs, long recoveredTs) {
    if (injectTs <= 0 || recoveredTs < injectTs) {
      return -1L;
    }
    if (degradedTs < 0) {
      return 0L;
    }
    return recoveredTs - injectTs;
  }

  public static long computeRtoMs(long injectTs, RecoveryResult result) {
    if (result == null || !result.isRecovered()) {
      return -1L;
    }
    return computeRtoMs(injectTs, result.getDegradedTs(), result.getRecoveredTs());
  }

  private static boolean isSyntheticRecovery(ChaosConfig chaos) {
    if (chaos == null || chaos.getMode() == null) {
      return false;
    }
    // Only noop skips TPS observation. "command" / chaosblade use real inject paths.
    return "noop".equalsIgnoreCase(chaos.getMode().trim());
  }

  private static double currentTps() {
    Object tpsObj = DriverMetricsBridge.snapshot().get("tps");
    return tpsObj instanceof Number ? ((Number) tpsObj).doubleValue() : 0.0;
  }

  /**
   * Fixed-size sliding window that maintains the average of recent values.
   * Drops the oldest sample when full (FIFO).
   */
  static final class SlidingWindow {
    private final ArrayList<Double> samples = new ArrayList<Double>();
    private final int maxSize;
    private double sum;

    SlidingWindow(int maxSize) {
      this.maxSize = Math.max(maxSize, 1);
    }

    synchronized void add(double value) {
      samples.add(value);
      sum += value;
      if (samples.size() > maxSize) {
        sum -= samples.remove(0);
      }
    }

    synchronized double average() {
      int size = samples.size();
      return size > 0 ? sum / size : 0.0;
    }

    synchronized void reset() {
      samples.clear();
      sum = 0;
    }
  }
}
