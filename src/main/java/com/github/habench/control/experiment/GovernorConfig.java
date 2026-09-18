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

public class GovernorConfig {
  private boolean enabled = true;
  private long targetTps = 0;
  private double nopmLimitPerWarehouse = 12.86;
  private int adjustIntervalSec = 10;
  private double minThinkMultiplier = 0.1;
  private double maxThinkMultiplier = 50.0;

  public boolean isEnabled() {
    return enabled;
  }

  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  public long getTargetTps() {
    return targetTps;
  }

  public void setTargetTps(long targetTps) {
    this.targetTps = targetTps;
  }

  public double getNopmLimitPerWarehouse() {
    return nopmLimitPerWarehouse;
  }

  public void setNopmLimitPerWarehouse(double nopmLimitPerWarehouse) {
    this.nopmLimitPerWarehouse = nopmLimitPerWarehouse;
  }

  public int getAdjustIntervalSec() {
    return adjustIntervalSec;
  }

  public void setAdjustIntervalSec(int adjustIntervalSec) {
    this.adjustIntervalSec = adjustIntervalSec;
  }

  public double getMinThinkMultiplier() {
    return minThinkMultiplier;
  }

  public void setMinThinkMultiplier(double minThinkMultiplier) {
    this.minThinkMultiplier = minThinkMultiplier;
  }

  public double getMaxThinkMultiplier() {
    return maxThinkMultiplier;
  }

  public void setMaxThinkMultiplier(double maxThinkMultiplier) {
    this.maxThinkMultiplier = maxThinkMultiplier;
  }
}
