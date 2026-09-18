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

package com.github.habench.control.experiment;

public class PhaseConfig {
  /** When &gt; 0, driver runs for exactly this many seconds (warmup + steady share the window). */
  private int loadDurationSec = 0;
  private int warmingUpSec = 120;
  private int steadySec = 60;
  private int postSteadySec = 60;
  /** When false, warmup waits the full {@link #warmingUpSec} even after TPM is ready. */
  private boolean warmupEarlyExit = true;
  private int rampupMinsOverride = 1;
  private int runMinsOverride = 1440;
  private double degradeTpmRatio = 0.5;
  private double recoveryTpmRatio = 0.95;
  private int recoveryStableSec = 30;
  private int recoveryTimeoutSec = 600;
  private int degradeDetectTimeoutSec = 120;
  /** Seconds to wait for in-flight JDBC work to finish before HA fault inject / snapshot. */
  private int quiesceDrainSec = 10;
  /**
   * When true, pause all load and drain in-flight work before chaos inject, then resume with a
   * full reconnect (TPS drops to 0 during the window). When false (default), keep pressing during
   * fault; only workers that hit a dead connection reconnect. Accounting begin/end snapshots still
   * quiesce independently.
   */
  private boolean quiesceBeforeFault = false;
  /**
   * Seconds to average TPS when recording steady baseline (poll every 2s). Avoids capturing a
   * single post-quiesce dip. {@code 0} falls back to one instantaneous sample.
   */
  private int steadyTpsSampleSec = 20;
  /**
   * After node recover, wait this many seconds before closing a per-fault RPO window
   * (lets sticky clients error/reconnect). Default 15s.
   */
  private int rpoSettleSec = 15;

  public int getLoadDurationSec() {
    return loadDurationSec;
  }

  public void setLoadDurationSec(int loadDurationSec) {
    this.loadDurationSec = loadDurationSec;
  }

  public boolean isWarmupEarlyExit() {
    return warmupEarlyExit;
  }

  public void setWarmupEarlyExit(boolean warmupEarlyExit) {
    this.warmupEarlyExit = warmupEarlyExit;
  }

  public int getWarmingUpSec() {
    return warmingUpSec;
  }

  public void setWarmingUpSec(int warmingUpSec) {
    this.warmingUpSec = warmingUpSec;
  }

  public int getSteadySec() {
    return steadySec;
  }

  public void setSteadySec(int steadySec) {
    this.steadySec = steadySec;
  }

  public int getPostSteadySec() {
    return postSteadySec;
  }

  public void setPostSteadySec(int postSteadySec) {
    this.postSteadySec = postSteadySec;
  }

  public int getRampupMinsOverride() {
    return rampupMinsOverride;
  }

  public void setRampupMinsOverride(int rampupMinsOverride) {
    this.rampupMinsOverride = rampupMinsOverride;
  }

  public int getRunMinsOverride() {
    return runMinsOverride;
  }

  public void setRunMinsOverride(int runMinsOverride) {
    this.runMinsOverride = runMinsOverride;
  }

  public double getDegradeTpmRatio() {
    return degradeTpmRatio;
  }

  public void setDegradeTpmRatio(double degradeTpmRatio) {
    this.degradeTpmRatio = degradeTpmRatio;
  }

  public double getRecoveryTpmRatio() {
    return recoveryTpmRatio;
  }

  public void setRecoveryTpmRatio(double recoveryTpmRatio) {
    this.recoveryTpmRatio = recoveryTpmRatio;
  }

  public int getRecoveryStableSec() {
    return recoveryStableSec;
  }

  public void setRecoveryStableSec(int recoveryStableSec) {
    this.recoveryStableSec = recoveryStableSec;
  }

  public int getRecoveryTimeoutSec() {
    return recoveryTimeoutSec;
  }

  public void setRecoveryTimeoutSec(int recoveryTimeoutSec) {
    this.recoveryTimeoutSec = recoveryTimeoutSec;
  }

  public int getDegradeDetectTimeoutSec() {
    return degradeDetectTimeoutSec;
  }

  public void setDegradeDetectTimeoutSec(int degradeDetectTimeoutSec) {
    this.degradeDetectTimeoutSec = degradeDetectTimeoutSec;
  }

  public int getQuiesceDrainSec() {
    return quiesceDrainSec;
  }

  public void setQuiesceDrainSec(int quiesceDrainSec) {
    this.quiesceDrainSec = quiesceDrainSec;
  }

  public boolean isQuiesceBeforeFault() {
    return quiesceBeforeFault;
  }

  public void setQuiesceBeforeFault(boolean quiesceBeforeFault) {
    this.quiesceBeforeFault = quiesceBeforeFault;
  }

  public int getSteadyTpsSampleSec() {
    return steadyTpsSampleSec;
  }

  public void setSteadyTpsSampleSec(int steadyTpsSampleSec) {
    this.steadyTpsSampleSec = steadyTpsSampleSec;
  }

  public int getRpoSettleSec() {
    return rpoSettleSec;
  }

  public void setRpoSettleSec(int rpoSettleSec) {
    this.rpoSettleSec = rpoSettleSec;
  }
}
