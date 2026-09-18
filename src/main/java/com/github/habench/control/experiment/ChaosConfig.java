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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ChaosConfig {
  private boolean enabled = false;
  /** noop | command | chaosblade | docker */
  private String mode = "noop";
  private String command = "";

  /** Preset scenario id (see ChaosScenarioCatalog). */
  private String scenario = "kill-db-process";
  /** ChaosBlade execution target: local (same host) or remote (SSH to targetHost). */
  private String bladeTarget = "local";
  private String bladePath = "auto";
  private String targetHost = "";
  private String sshUser = "root";
  private int sshPort = 22;
  private String sshIdentityFile = "";

  /** ChaosBlade --process matcher; empty until set (e.g. postgres / mysqld). */
  private String processName = "";
  /** Target process id(s) for ChaosBlade --pid; comma/space-separated or use {@link #processIds}. */
  private String processId = "";
  /** Multiple PIDs (YAML list); merged with {@link #processId}. */
  private List<String> processIds = new ArrayList<String>();
  private String processCmd = "";
  private String signal = "9";

  private String networkInterface = "eth0";
  private String delayTimeMs = "3000";
  private String delayOffsetMs = "";
  private String lossPercent = "100";
  private String localPort = "";
  private String remotePort = "";
  private String destinationIp = "";
  private String cpuPercent = "80";

  /** Blade experiment auto timeout (seconds). 0 = until destroy. */
  private int durationSec = 0;
  private boolean autoDestroy = true;

  /** Override scenario; tokens after {@code blade create}. */
  private List<String> createArgs = new ArrayList<String>();
  private Map<String, String> params = new LinkedHashMap<String, String>();

  /**
   * Multiple local/remote ChaosBlade targets (host + PID). When set, overrides top-level
   * bladeTarget / targetHost / processId for injection.
   */
  private List<ChaosBladeTarget> bladeTargets = new ArrayList<ChaosBladeTarget>();
  /**
   * When {@link #bladeTargets} has multiple entries: {@code random} (default) injects one host per
   * experiment; {@code all} injects every listed host (legacy).
   */
  private String targetSelection = "random";

  /**
   * Cyclic fault injection: wait {@link #cycleIntervalSec} → inject → hold fault
   * {@link #faultDurationSec} (default = cycle interval) → recover → repeat.
   * {@code 0} keeps legacy single-shot HA fault path.
   */
  private int cycleIntervalSec = 0;
  /**
   * How long to keep the fault after inject before running recoverCommand (seconds).
   * {@code 0} = same as {@link #cycleIntervalSec} when cyclic; otherwise recover right after
   * RTO measurement.
   */
  private int faultDurationSec = 0;
  /** Max fault rounds; {@code 0} = until load window ends. */
  private int cycleCount = 0;
  /**
   * Shell command to restore an irreversible fault (e.g. kill-process) on the injected host.
   * Executed via SSH for remote blade targets.
   */
  private String recoverCommand = "";
  /**
   * Seconds to poll process/port after {@link #recoverCommand}. {@code 0} uses the platform
   * default (180s) so OB/TiDB long restarts are not cut off early.
   */
  private int recoverVerifyTimeoutSec = 0;

  /** Docker mode: compose file path (relative to run dir or absolute). */
  private String dockerComposeFile = "deploy/docker/docker-compose.sample-3node.yml";
  private String dockerProjectName = "habench-db";
  private String containerPrefix = "habench-db";
  private String targetContainer = "";
  private String dockerNetwork = "";
  private String dockerImage = "";
  /**
   * Binary inside the sample container used for vendor cluster {@code init}.
   * Empty skips init (default PostgreSQL sample needs none).
   */
  private String dockerInitBinary = "";
  /** Host-mapped SQL port of node1; sample PG layout uses 5432, 5433, 5434. */
  private int sqlPortBase = 5432;
  private boolean autoStartCluster = true;
  private boolean autoStopCluster = false;
  private boolean autoRecoverContainer = true;
  private int clusterReadyTimeoutSec = 180;

  public boolean isEnabled() {
    return enabled;
  }

  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  public String getMode() {
    return mode;
  }

  public void setMode(String mode) {
    this.mode = mode;
  }

  public String getCommand() {
    return command;
  }

  public void setCommand(String command) {
    this.command = command;
  }

  public String getScenario() {
    return scenario;
  }

  public void setScenario(String scenario) {
    this.scenario = scenario;
  }

  public String getBladeTarget() {
    return bladeTarget;
  }

  public void setBladeTarget(String bladeTarget) {
    this.bladeTarget = bladeTarget;
  }

  /** True when ChaosBlade runs on a remote host via SSH. */
  public boolean isBladeRemote() {
    if (bladeTarget != null && !bladeTarget.trim().isEmpty()) {
      return "remote".equalsIgnoreCase(bladeTarget.trim());
    }
    return targetHost != null && !targetHost.trim().isEmpty();
  }

  public String getBladePath() {
    return bladePath;
  }

  public void setBladePath(String bladePath) {
    this.bladePath = bladePath;
  }

  public String getTargetHost() {
    return targetHost;
  }

  public void setTargetHost(String targetHost) {
    this.targetHost = targetHost;
  }

  public String getSshUser() {
    return sshUser;
  }

  public void setSshUser(String sshUser) {
    this.sshUser = sshUser;
  }

  public int getSshPort() {
    return sshPort;
  }

  public void setSshPort(int sshPort) {
    this.sshPort = sshPort;
  }

  public String getSshIdentityFile() {
    return sshIdentityFile;
  }

  public void setSshIdentityFile(String sshIdentityFile) {
    this.sshIdentityFile = sshIdentityFile;
  }

  public String getProcessName() {
    return processName;
  }

  public void setProcessName(String processName) {
    this.processName = processName;
  }

  public String getProcessId() {
    return processId;
  }

  public void setProcessId(String processId) {
    this.processId = processId;
  }

  public List<String> getProcessIds() {
    return processIds;
  }

  public void setProcessIds(List<String> processIds) {
    this.processIds = processIds;
  }

  /**
   * All configured PIDs from {@link #processIds} and parsed {@link #processId}
   * (comma, semicolon, or whitespace separated).
   */
  public List<String> resolveProcessIds() {
    List<String> ids = new ArrayList<String>();
    if (processIds != null) {
      for (String id : processIds) {
        if (id != null && !id.trim().isEmpty()) {
          ids.add(id.trim());
        }
      }
    }
    if (processId != null && !processId.trim().isEmpty()) {
      for (String part : processId.trim().split("[,;\\s]+")) {
        if (!part.isEmpty()) {
          ids.add(part);
        }
      }
    }
    return ids;
  }

  public String getProcessCmd() {
    return processCmd;
  }

  public void setProcessCmd(String processCmd) {
    this.processCmd = processCmd;
  }

  public String getSignal() {
    return signal;
  }

  public void setSignal(String signal) {
    this.signal = signal;
  }

  public String getNetworkInterface() {
    return networkInterface;
  }

  public void setNetworkInterface(String networkInterface) {
    this.networkInterface = networkInterface;
  }

  public String getDelayTimeMs() {
    return delayTimeMs;
  }

  public void setDelayTimeMs(String delayTimeMs) {
    this.delayTimeMs = delayTimeMs;
  }

  public String getDelayOffsetMs() {
    return delayOffsetMs;
  }

  public void setDelayOffsetMs(String delayOffsetMs) {
    this.delayOffsetMs = delayOffsetMs;
  }

  public String getLossPercent() {
    return lossPercent;
  }

  public void setLossPercent(String lossPercent) {
    this.lossPercent = lossPercent;
  }

  public String getLocalPort() {
    return localPort;
  }

  public void setLocalPort(String localPort) {
    this.localPort = localPort;
  }

  public String getRemotePort() {
    return remotePort;
  }

  public void setRemotePort(String remotePort) {
    this.remotePort = remotePort;
  }

  public String getDestinationIp() {
    return destinationIp;
  }

  public void setDestinationIp(String destinationIp) {
    this.destinationIp = destinationIp;
  }

  public String getCpuPercent() {
    return cpuPercent;
  }

  public void setCpuPercent(String cpuPercent) {
    this.cpuPercent = cpuPercent;
  }

  public int getDurationSec() {
    return durationSec;
  }

  public void setDurationSec(int durationSec) {
    this.durationSec = durationSec;
  }

  public boolean isAutoDestroy() {
    return autoDestroy;
  }

  public void setAutoDestroy(boolean autoDestroy) {
    this.autoDestroy = autoDestroy;
  }

  public List<String> getCreateArgs() {
    return createArgs;
  }

  public void setCreateArgs(List<String> createArgs) {
    this.createArgs = createArgs;
  }

  public Map<String, String> getParams() {
    return params;
  }

  public void setParams(Map<String, String> params) {
    this.params = params;
  }

  public List<ChaosBladeTarget> getBladeTargets() {
    return bladeTargets;
  }

  public void setBladeTargets(List<ChaosBladeTarget> bladeTargets) {
    this.bladeTargets = bladeTargets;
  }

  public String getTargetSelection() {
    return targetSelection;
  }

  public void setTargetSelection(String targetSelection) {
    this.targetSelection = targetSelection;
  }

  public int getCycleIntervalSec() {
    return cycleIntervalSec;
  }

  public void setCycleIntervalSec(int cycleIntervalSec) {
    this.cycleIntervalSec = cycleIntervalSec;
  }

  public int getFaultDurationSec() {
    return faultDurationSec;
  }

  public void setFaultDurationSec(int faultDurationSec) {
    this.faultDurationSec = faultDurationSec;
  }

  /**
   * Seconds to keep the injected fault before recoverCommand.
   * Cyclic + unset → {@link #cycleIntervalSec}; otherwise the explicit value (or 0).
   */
  public int resolveFaultDurationSec() {
    if (faultDurationSec > 0) {
      return faultDurationSec;
    }
    if (isCyclic() && cycleIntervalSec > 0) {
      return cycleIntervalSec;
    }
    return 0;
  }

  public int getCycleCount() {
    return cycleCount;
  }

  public void setCycleCount(int cycleCount) {
    this.cycleCount = cycleCount;
  }

  public String getRecoverCommand() {
    return recoverCommand;
  }

  public void setRecoverCommand(String recoverCommand) {
    this.recoverCommand = recoverCommand;
  }

  public int getRecoverVerifyTimeoutSec() {
    return recoverVerifyTimeoutSec;
  }

  public void setRecoverVerifyTimeoutSec(int recoverVerifyTimeoutSec) {
    this.recoverVerifyTimeoutSec = recoverVerifyTimeoutSec;
  }

  /** Effective recover liveness timeout (default 180s when unset/non-positive). */
  public int resolveRecoverVerifyTimeoutSec() {
    return recoverVerifyTimeoutSec > 0 ? recoverVerifyTimeoutSec : 180;
  }

  public boolean isCyclic() {
    return cycleIntervalSec > 0;
  }

  /** Returns true when the chaos mode is {@code docker}. */
  public boolean isDockerMode() {
    return mode != null && "docker".equalsIgnoreCase(mode.trim());
  }

  public String getDockerComposeFile() {
    return dockerComposeFile;
  }

  public void setDockerComposeFile(String dockerComposeFile) {
    this.dockerComposeFile = dockerComposeFile;
  }

  public String getDockerProjectName() {
    return dockerProjectName;
  }

  public void setDockerProjectName(String dockerProjectName) {
    this.dockerProjectName = dockerProjectName;
  }

  public String getContainerPrefix() {
    return containerPrefix;
  }

  public void setContainerPrefix(String containerPrefix) {
    this.containerPrefix = containerPrefix;
  }

  public String getTargetContainer() {
    return targetContainer;
  }

  public void setTargetContainer(String targetContainer) {
    this.targetContainer = targetContainer;
  }

  public String getDockerNetwork() {
    return dockerNetwork;
  }

  public void setDockerNetwork(String dockerNetwork) {
    this.dockerNetwork = dockerNetwork;
  }

  public String getDockerImage() {
    return dockerImage;
  }

  public void setDockerImage(String dockerImage) {
    this.dockerImage = dockerImage;
  }

  public String getDockerInitBinary() {
    return dockerInitBinary;
  }

  public void setDockerInitBinary(String dockerInitBinary) {
    this.dockerInitBinary = dockerInitBinary;
  }

  public int getSqlPortBase() {
    return sqlPortBase;
  }

  public void setSqlPortBase(int sqlPortBase) {
    this.sqlPortBase = sqlPortBase;
  }

  public boolean isAutoStartCluster() {
    return autoStartCluster;
  }

  public void setAutoStartCluster(boolean autoStartCluster) {
    this.autoStartCluster = autoStartCluster;
  }

  public boolean isAutoStopCluster() {
    return autoStopCluster;
  }

  public void setAutoStopCluster(boolean autoStopCluster) {
    this.autoStopCluster = autoStopCluster;
  }

  public boolean isAutoRecoverContainer() {
    return autoRecoverContainer;
  }

  public void setAutoRecoverContainer(boolean autoRecoverContainer) {
    this.autoRecoverContainer = autoRecoverContainer;
  }

  public int getClusterReadyTimeoutSec() {
    return clusterReadyTimeoutSec;
  }

  public void setClusterReadyTimeoutSec(int clusterReadyTimeoutSec) {
    this.clusterReadyTimeoutSec = clusterReadyTimeoutSec;
  }
}
