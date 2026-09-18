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

package com.github.habench.control.orchestrator;

import com.github.habench.metric.MetricFormat;

public final class ExperimentReport {
  /** Business failover RTO: inject → TPS recovered (worst cycle). -1 = not measured. */
  private long rtoMs = -1;
  /**
   * Node restart duration: recoverCommand start → process/port live (worst cycle).
   * Independent of business RTO. -1 = not measured.
   */
  private long nodeRestartMs = -1;
  /**
   * Legacy / insert-HA RPO request metric:
   * <ul>
   *   <li>legacy: max(0, baselineSuccess − postSuccess)</li>
   *   <li>accounting HA: rows missing vs baseline+accounted (client-seen loss)</li>
   * </ul>
   */
  private long rpoRequests;
  /** Absolute row-count gap used for reporting (|post − expected| or legacy abs deltas). */
  private long rpoDataRows;
  /** Client-accounted inserts during accounting window (insert HA only). */
  private long accountedInserts;
  /** null until consistency verify completes */
  private Boolean verifyPassed;
  private String verifyMessage = "";
  private double steadyTps;

  public long getRtoMs() {
    return rtoMs;
  }

  public void setRtoMs(long rtoMs) {
    this.rtoMs = rtoMs;
  }

  public long getNodeRestartMs() {
    return nodeRestartMs;
  }

  public void setNodeRestartMs(long nodeRestartMs) {
    this.nodeRestartMs = nodeRestartMs;
  }

  public long getRpoRequests() {
    return rpoRequests;
  }

  public void setRpoRequests(long rpoRequests) {
    this.rpoRequests = rpoRequests;
  }

  public long getRpoDataRows() {
    return rpoDataRows;
  }

  public void setRpoDataRows(long rpoDataRows) {
    this.rpoDataRows = rpoDataRows;
  }

  public long getAccountedInserts() {
    return accountedInserts;
  }

  public void setAccountedInserts(long accountedInserts) {
    this.accountedInserts = accountedInserts;
  }

  public Boolean getVerifyPassed() {
    return verifyPassed;
  }

  public void setVerifyPassed(Boolean verifyPassed) {
    this.verifyPassed = verifyPassed;
  }

  public String getVerifyMessage() {
    return verifyMessage;
  }

  public void setVerifyMessage(String verifyMessage) {
    this.verifyMessage = verifyMessage;
  }

  public double getSteadyTps() {
    return steadyTps;
  }

  public void setSteadyTps(double steadyTps) {
    this.steadyTps = MetricFormat.round1(steadyTps);
  }
}
