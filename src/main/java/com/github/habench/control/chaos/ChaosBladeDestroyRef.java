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

/** Maps a blade experiment uid to the host where it was created. */
public final class ChaosBladeDestroyRef {
  private final String uid;
  private final ChaosBladeEndpoint endpoint;
  /** Optional host-specific recover shell; empty → use chaos.recoverCommand. */
  private final String recoverCommand;
  /** Optional SQL listen port for post-recover liveness check. */
  private final int sqlPort;
  /** Optional JVM cmdline fragment for post-recover liveness (pgrep -f). */
  private final String processCmd;

  public ChaosBladeDestroyRef(String uid, ChaosBladeEndpoint endpoint) {
    this(uid, endpoint, "", 0, "");
  }

  public ChaosBladeDestroyRef(String uid, ChaosBladeEndpoint endpoint, String recoverCommand,
      int sqlPort) {
    this(uid, endpoint, recoverCommand, sqlPort, "");
  }

  public ChaosBladeDestroyRef(String uid, ChaosBladeEndpoint endpoint, String recoverCommand,
      int sqlPort, String processCmd) {
    this.uid = uid;
    this.endpoint = endpoint;
    this.recoverCommand = recoverCommand != null ? recoverCommand : "";
    this.sqlPort = sqlPort;
    this.processCmd = processCmd != null ? processCmd : "";
  }

  public String getUid() {
    return uid;
  }

  public ChaosBladeEndpoint getEndpoint() {
    return endpoint;
  }

  public String getRecoverCommand() {
    return recoverCommand;
  }

  public int getSqlPort() {
    return sqlPort;
  }

  public String getProcessCmd() {
    return processCmd;
  }
}
