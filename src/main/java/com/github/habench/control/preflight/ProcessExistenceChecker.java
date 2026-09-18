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

package com.github.habench.control.preflight;

import java.io.File;
import java.util.regex.Pattern;

import com.github.habench.control.chaos.ChaosBladeEndpoint;
import com.github.habench.control.chaos.ChaosSshExecutor;

/** Verifies target OS processes exist on local or remote hosts before chaos injection. */
public final class ProcessExistenceChecker {
  private static final Pattern SAFE_PID = Pattern.compile("^[0-9]+$");
  private static final Pattern SAFE_NAME = Pattern.compile("^[A-Za-z0-9_.-]+$");

  private ProcessExistenceChecker() {}

  public static void requirePid(ChaosBladeEndpoint endpoint, String pid) throws Exception {
    if (pid == null || pid.isEmpty()) {
      return;
    }
    if (!SAFE_PID.matcher(pid).matches()) {
      throw new IllegalArgumentException("invalid process id: " + pid);
    }
    if (endpoint.isRemote()) {
      int code = ChaosSshExecutor.runRemoteShell(endpoint, remotePidExistsCommand(pid));
      if (code != 0) {
        throw new IllegalStateException(
            "process pid=" + pid + " not found on remote host " + endpoint.label());
      }
      return;
    }
    if (!localPidExists(pid)) {
      throw new IllegalStateException("process pid=" + pid + " not found on local host");
    }
  }

  public static void requireProcessName(ChaosBladeEndpoint endpoint, String processName)
      throws Exception {
    if (processName == null || processName.trim().isEmpty()) {
      return;
    }
    String name = processName.trim();
    if (!SAFE_NAME.matcher(name).matches()) {
      throw new IllegalArgumentException("invalid process name: " + name);
    }
    if (endpoint.isRemote()) {
      int code = ChaosSshExecutor.runRemoteShell(endpoint, remoteProcessNameExistsCommand(name));
      if (code != 0) {
        throw new IllegalStateException(
            "no running process named '" + name + "' on remote host " + endpoint.label());
      }
      return;
    }
    if (!localProcessNameExists(name)) {
      throw new IllegalStateException("no running process named '" + name + "' on local host");
    }
  }

  public static void requireProcessCmd(ChaosBladeEndpoint endpoint, String processCmd)
      throws Exception {
    if (processCmd == null || processCmd.trim().isEmpty()) {
      return;
    }
    String cmd = processCmd.trim();
    if (cmd.contains("'")) {
      throw new IllegalArgumentException("processCmd contains unsupported characters");
    }
    if (endpoint.isRemote()) {
      int code = ChaosSshExecutor.runRemoteShell(endpoint, "pgrep -f '" + cmd + "' >/dev/null 2>&1");
      if (code != 0) {
        throw new IllegalStateException(
            "no process matching processCmd on remote host " + endpoint.label());
      }
      return;
    }
    int code = new ProcessBuilder("sh", "-c", "pgrep -f '" + cmd + "' >/dev/null 2>&1").start()
        .waitFor();
    if (code != 0) {
      throw new IllegalStateException("no process matching processCmd on local host");
    }
  }

  private static boolean localPidExists(String pid) {
    File proc = new File("/proc", pid);
    return proc.isDirectory();
  }

  private static boolean localProcessNameExists(String processName) throws Exception {
    int code = new ProcessBuilder("sh", "-c",
        "pidof " + processName + " >/dev/null 2>&1 || pgrep -x " + processName
            + " >/dev/null 2>&1").start().waitFor();
    return code == 0;
  }

  private static String remotePidExistsCommand(String pid) {
    return "kill -0 " + pid + " 2>/dev/null || test -d /proc/" + pid;
  }

  private static String remoteProcessNameExistsCommand(String processName) {
    return "pidof " + processName + " >/dev/null 2>&1 || pgrep -x " + processName
        + " >/dev/null 2>&1";
  }
}
