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
import java.util.List;

/**
 * One ChaosBlade execution target (local or remote host) with optional process id(s).
 */
public class ChaosBladeTarget {
  /** local | remote; empty inherits {@link ChaosConfig#getBladeTarget()}. */
  private String bladeTarget = "";
  private String targetHost = "";
  private String sshUser = "";
  private int sshPort = 0;
  private String sshIdentityFile = "";
  private String bladePath = "";
  private String processName = "";
  /** Match {@code pgrep -f} when set; preferred over static {@link #processId} at inject time. */
  private String processCmd = "";
  /** SQL listen port; PID is resolved via {@code ss}/{@code lsof} before each inject. */
  private int sqlPort = 0;
  /**
   * Optional host-specific recover shell after irreversible kill. Empty inherits
   * {@link ChaosConfig#getRecoverCommand()}. Placeholders: {@code {host}} {@code {sqlPort}}
   * {@code {processName}}.
   */
  private String recoverCommand = "";
  /**
   * Optional host-specific inject shell (e.g. {@code systemctl stop tidb-4000}). When set,
   * ChaosBlade create is skipped for this target — useful when systemd {@code Restart=always}
   * would immediately revive a killed process.
   */
  private String injectCommand = "";
  private String processId = "";
  private List<String> processIds = new ArrayList<String>();

  public String getBladeTarget() {
    return bladeTarget;
  }

  public void setBladeTarget(String bladeTarget) {
    this.bladeTarget = bladeTarget;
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

  public String getBladePath() {
    return bladePath;
  }

  public void setBladePath(String bladePath) {
    this.bladePath = bladePath;
  }

  public String getProcessName() {
    return processName;
  }

  public void setProcessName(String processName) {
    this.processName = processName;
  }

  public String getProcessCmd() {
    return processCmd;
  }

  public void setProcessCmd(String processCmd) {
    this.processCmd = processCmd;
  }

  public int getSqlPort() {
    return sqlPort;
  }

  public void setSqlPort(int sqlPort) {
    this.sqlPort = sqlPort;
  }

  public String getRecoverCommand() {
    return recoverCommand;
  }

  public void setRecoverCommand(String recoverCommand) {
    this.recoverCommand = recoverCommand;
  }

  public String getInjectCommand() {
    return injectCommand;
  }

  public void setInjectCommand(String injectCommand) {
    this.injectCommand = injectCommand;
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

  public boolean isRemote(ChaosConfig defaults) {
    if (bladeTarget != null && !bladeTarget.trim().isEmpty()) {
      return "remote".equalsIgnoreCase(bladeTarget.trim());
    }
    if (targetHost != null && !targetHost.trim().isEmpty()) {
      return true;
    }
    return defaults != null && defaults.isBladeRemote();
  }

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
}
