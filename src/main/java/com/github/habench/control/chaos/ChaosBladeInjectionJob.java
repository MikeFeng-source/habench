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

/** One ChaosBlade {@code create} (or remote inject shell) on an endpoint. */
public final class ChaosBladeInjectionJob {
  private final ChaosBladeEndpoint endpoint;
  private final String pid;
  private final String recoverCommand;
  private final String injectCommand;
  private final int sqlPort;
  private final String processCmd;

  public ChaosBladeInjectionJob(ChaosBladeEndpoint endpoint, String pid) {
    this(endpoint, pid, "", "", 0, "");
  }

  public ChaosBladeInjectionJob(ChaosBladeEndpoint endpoint, String pid, String recoverCommand,
      int sqlPort) {
    this(endpoint, pid, recoverCommand, "", sqlPort, "");
  }

  public ChaosBladeInjectionJob(ChaosBladeEndpoint endpoint, String pid, String recoverCommand,
      String injectCommand, int sqlPort) {
    this(endpoint, pid, recoverCommand, injectCommand, sqlPort, "");
  }

  public ChaosBladeInjectionJob(ChaosBladeEndpoint endpoint, String pid, String recoverCommand,
      String injectCommand, int sqlPort, String processCmd) {
    this.endpoint = endpoint;
    this.pid = pid;
    this.recoverCommand = recoverCommand != null ? recoverCommand : "";
    this.injectCommand = injectCommand != null ? injectCommand : "";
    this.sqlPort = sqlPort;
    this.processCmd = processCmd != null ? processCmd : "";
  }

  public ChaosBladeEndpoint getEndpoint() {
    return endpoint;
  }

  public String getPid() {
    return pid;
  }

  public String getRecoverCommand() {
    return recoverCommand;
  }

  public String getInjectCommand() {
    return injectCommand;
  }

  public boolean hasInjectCommand() {
    return injectCommand != null && !injectCommand.trim().isEmpty();
  }

  public int getSqlPort() {
    return sqlPort;
  }

  public String getProcessCmd() {
    return processCmd;
  }
}
