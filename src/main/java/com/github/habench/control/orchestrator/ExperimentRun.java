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

import java.util.ArrayList;
import java.util.List;

import com.github.habench.control.chaos.ChaosInjectionResult;
import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.control.experiment.ExperimentPhase;
import com.github.habench.control.verify.DataSnapshot;
import com.github.habench.control.verify.FaultRpoSample;
import com.github.habench.control.verify.VerifyResult;

public final class ExperimentRun {
  private final String experimentId;
  private final ExperimentConfig config;
  private volatile ExperimentPhase phase = ExperimentPhase.CREATED;
  private final List<ExperimentEvent> timeline = new ArrayList<ExperimentEvent>();
  private DataSnapshot baselineSnapshot;
  private DataSnapshot postSnapshot;
  private double steadyTps;
  private long baselineSuccessCount;
  private long postSuccessCount;
  private long faultInjectTs = -1;
  private long faultDegradedTs = -1;
  private long faultRecoverTs = -1;
  /** Per-fault business RTO samples (ms); cyclic chaos appends one entry per inject. */
  private final List<Long> cycleRtoMs = new ArrayList<Long>();
  /** Per-fault node restart samples (ms): recoverCommand → process live. */
  private final List<Long> cycleNodeRestartMs = new ArrayList<Long>();
  /** Per-fault RPO samples when {@code verify.rpoWindow=per-fault}. */
  private final List<FaultRpoSample> faultRpoSamples = new ArrayList<FaultRpoSample>();
  private ExperimentReport report = new ExperimentReport();
  private VerifyResult verifyResult;
  private String failureReason;
  private ChaosInjectionResult chaosInjection;
  private boolean chaosDestroyed;

  public ExperimentRun(String experimentId, ExperimentConfig config) {
    this.experimentId = experimentId;
    this.config = config;
  }

  public String getExperimentId() {
    return experimentId;
  }

  public ExperimentConfig getConfig() {
    return config;
  }

  public ExperimentPhase getPhase() {
    return phase;
  }

  public void setPhase(ExperimentPhase phase) {
    this.phase = phase;
  }

  public List<ExperimentEvent> getTimeline() {
    return timeline;
  }

  public void addEvent(ExperimentPhase phase, String message) {
    timeline.add(new ExperimentEvent(phase, System.currentTimeMillis(), message));
  }

  public DataSnapshot getBaselineSnapshot() {
    return baselineSnapshot;
  }

  public void setBaselineSnapshot(DataSnapshot baselineSnapshot) {
    this.baselineSnapshot = baselineSnapshot;
  }

  public DataSnapshot getPostSnapshot() {
    return postSnapshot;
  }

  public void setPostSnapshot(DataSnapshot postSnapshot) {
    this.postSnapshot = postSnapshot;
  }

  public double getSteadyTps() {
    return steadyTps;
  }

  public void setSteadyTps(double steadyTps) {
    this.steadyTps = com.github.habench.metric.MetricFormat.round1(steadyTps);
  }

  public long getBaselineSuccessCount() {
    return baselineSuccessCount;
  }

  public void setBaselineSuccessCount(long baselineSuccessCount) {
    this.baselineSuccessCount = baselineSuccessCount;
  }

  public long getPostSuccessCount() {
    return postSuccessCount;
  }

  public void setPostSuccessCount(long postSuccessCount) {
    this.postSuccessCount = postSuccessCount;
  }

  public long getFaultInjectTs() {
    return faultInjectTs;
  }

  public void setFaultInjectTs(long faultInjectTs) {
    this.faultInjectTs = faultInjectTs;
  }

  public long getFaultDegradedTs() {
    return faultDegradedTs;
  }

  public void setFaultDegradedTs(long faultDegradedTs) {
    this.faultDegradedTs = faultDegradedTs;
  }

  public long getFaultRecoverTs() {
    return faultRecoverTs;
  }

  public void setFaultRecoverTs(long faultRecoverTs) {
    this.faultRecoverTs = faultRecoverTs;
  }

  public List<Long> getCycleRtoMs() {
    return cycleRtoMs;
  }

  public void addCycleRtoMs(long rtoMs) {
    cycleRtoMs.add(rtoMs);
  }

  public List<Long> getCycleNodeRestartMs() {
    return cycleNodeRestartMs;
  }

  public void addCycleNodeRestartMs(long restartMs) {
    cycleNodeRestartMs.add(restartMs);
  }

  public List<FaultRpoSample> getFaultRpoSamples() {
    return faultRpoSamples;
  }

  public void addFaultRpoSample(FaultRpoSample sample) {
    if (sample != null) {
      faultRpoSamples.add(sample);
    }
  }

  public ExperimentReport getReport() {
    return report;
  }

  public void setReport(ExperimentReport report) {
    this.report = report;
  }

  public VerifyResult getVerifyResult() {
    return verifyResult;
  }

  public void setVerifyResult(VerifyResult verifyResult) {
    this.verifyResult = verifyResult;
  }

  public String getFailureReason() {
    return failureReason;
  }

  public void setFailureReason(String failureReason) {
    this.failureReason = failureReason;
  }

  public ChaosInjectionResult getChaosInjection() {
    return chaosInjection;
  }

  public void setChaosInjection(ChaosInjectionResult chaosInjection) {
    this.chaosInjection = chaosInjection;
  }

  public boolean isChaosDestroyed() {
    return chaosDestroyed;
  }

  public void setChaosDestroyed(boolean chaosDestroyed) {
    this.chaosDestroyed = chaosDestroyed;
  }
}
