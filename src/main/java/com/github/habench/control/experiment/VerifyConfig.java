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

public class VerifyConfig {
  private boolean enabled = true;
  /** Absolute row-count tolerance for snapshot diffs / insert-HA expected vs actual. */
  private long maxRowDelta = 0;
  /**
   * Absolute tolerance for legacy {@code rpo_requests} (success-count drop).
   * {@code < 0} means do not fail on RPO request count (still reported).
   */
  private long maxRpoRequests = -1;
  /**
   * Force accounting-HA verify ({@code post ≈ baseline + accounted inserts}).
   * When false, auto-enabled for Sysbench insert-only and TSBS write paths.
   */
  private boolean accountingHa = false;
  /**
   * RPO accounting window:
   * <ul>
   *   <li>{@code per-fault} (default): open snapshot+counter at each inject, close after
   *       recover — short window, suitable for multi-hour HA cycles</li>
   *   <li>{@code full}: one window from steady baseline to final post (legacy; drifts on long runs)</li>
   * </ul>
   */
  private String rpoWindow = "per-fault";

  public boolean isEnabled() {
    return enabled;
  }

  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  public long getMaxRowDelta() {
    return maxRowDelta;
  }

  public void setMaxRowDelta(long maxRowDelta) {
    this.maxRowDelta = maxRowDelta;
  }

  public long getMaxRpoRequests() {
    return maxRpoRequests;
  }

  public void setMaxRpoRequests(long maxRpoRequests) {
    this.maxRpoRequests = maxRpoRequests;
  }

  public boolean isAccountingHa() {
    return accountingHa;
  }

  public void setAccountingHa(boolean accountingHa) {
    this.accountingHa = accountingHa;
  }

  public String getRpoWindow() {
    return rpoWindow;
  }

  public void setRpoWindow(String rpoWindow) {
    this.rpoWindow = rpoWindow;
  }

  /** True when RPO should be measured per inject/recover (default). */
  public boolean isPerFaultRpoWindow() {
    if (rpoWindow == null || rpoWindow.trim().isEmpty()) {
      return true;
    }
    String v = rpoWindow.trim().toLowerCase().replace('_', '-');
    return !"full".equals(v) && !"entire".equals(v) && !"all".equals(v);
  }
}
