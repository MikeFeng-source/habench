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

package com.github.habench.control.chaos;

import com.github.habench.control.experiment.ChaosBladeTarget;
import com.github.habench.control.experiment.ChaosConfig;

/** Resolved ChaosBlade SSH/local execution context. */
public final class ChaosBladeEndpoint {
  private final String bladePath;
  private final boolean remote;
  private final String targetHost;
  private final String sshUser;
  private final int sshPort;
  private final String sshIdentityFile;
  private final String processName;

  public ChaosBladeEndpoint(String bladePath, boolean remote, String targetHost, String sshUser,
      int sshPort, String sshIdentityFile, String processName) {
    this.bladePath = bladePath != null && !bladePath.isEmpty() ? bladePath : "auto";
    this.remote = remote;
    this.targetHost = targetHost != null ? targetHost : "";
    this.sshUser = sshUser != null && !sshUser.isEmpty() ? sshUser : "root";
    this.sshPort = sshPort > 0 ? sshPort : 22;
    this.sshIdentityFile = sshIdentityFile != null ? sshIdentityFile : "";
    this.processName = processName != null ? processName : "";
  }

  public static ChaosBladeEndpoint fromDefaults(ChaosConfig config) {
    return new ChaosBladeEndpoint(
        config.getBladePath(),
        config.isBladeRemote(),
        config.getTargetHost(),
        config.getSshUser(),
        config.getSshPort(),
        config.getSshIdentityFile(),
        config.getProcessName());
  }

  public static ChaosBladeEndpoint merge(ChaosConfig defaults, ChaosBladeTarget target) {
    boolean remote = target.isRemote(defaults);
    String host = pick(target.getTargetHost(), defaults.getTargetHost());
    String user = pick(target.getSshUser(), defaults.getSshUser());
    int port = target.getSshPort() > 0 ? target.getSshPort() : defaults.getSshPort();
    String identity = pick(target.getSshIdentityFile(), defaults.getSshIdentityFile());
    String blade = pick(target.getBladePath(), defaults.getBladePath());
    String proc = pick(target.getProcessName(), defaults.getProcessName());
    return new ChaosBladeEndpoint(blade, remote, host, user, port, identity, proc);
  }

  private static String pick(String override, String fallback) {
    if (override != null && !override.trim().isEmpty()) {
      return override.trim();
    }
    return fallback != null ? fallback : "";
  }

  public String getBladePath() {
    return bladePath;
  }

  public boolean isRemote() {
    return remote;
  }

  public String getTargetHost() {
    return targetHost;
  }

  public String getSshUser() {
    return sshUser;
  }

  public int getSshPort() {
    return sshPort;
  }

  public String getSshIdentityFile() {
    return sshIdentityFile;
  }

  public String getProcessName() {
    return processName;
  }

  public String label() {
    return remote ? sshUser + "@" + targetHost : "local";
  }
}
