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

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Resolves OS process IDs at injection time (after restarts PIDs change). */
public final class ChaosProcessPidResolver {
  private static final Logger log = LogManager.getLogger(ChaosProcessPidResolver.class);
  private static final Pattern SAFE_PID = Pattern.compile("^[0-9]+$");

  private ChaosProcessPidResolver() {}

  /**
   * Picks live PID(s): {@code sqlPort} or {@code processCmd} when set, otherwise static IDs.
   *
   * <p>When none of those are set but {@code processName} is present, returns an empty list so
   * ChaosBlade can match {@code --process} (no host PID probe). That is not a misconfiguration.
   */
  public static List<String> resolvePids(ChaosBladeEndpoint endpoint, int sqlPort, String processCmd,
      List<String> staticPids) throws Exception {
    return resolvePids(endpoint, sqlPort, processCmd, staticPids, null);
  }

  public static List<String> resolvePids(ChaosBladeEndpoint endpoint, int sqlPort, String processCmd,
      List<String> staticPids, String processName) throws Exception {
    if (sqlPort > 0) {
      String pid = resolveBySqlPort(endpoint, sqlPort);
      log.info("ChaosBlade live PID sqlPort={} -> pid={} on {}", sqlPort, pid, endpoint.label());
      return singleton(pid);
    }
    if (processCmd != null && !processCmd.trim().isEmpty()) {
      List<String> pids = resolveByProcessCmd(endpoint, processCmd.trim());
      log.info("ChaosBlade live PID processCmd={} -> {} on {}", processCmd, pids, endpoint.label());
      return pids;
    }
    if (staticPids != null && !staticPids.isEmpty()) {
      log.info("ChaosBlade using static PIDs={} on {} (not resolved at runtime)",
          staticPids, endpoint.label());
      return staticPids;
    }
    if (processName != null && !processName.trim().isEmpty()) {
      log.debug("ChaosBlade PID probe skipped on {}; blade will use --process {}",
          endpoint.label(), processName.trim());
      return new ArrayList<String>();
    }
    log.warn("ChaosBlade no PID resolution method configured on {}. "
        + "Set sqlPort, processCmd, processIds, or processName in bladeTargets/chaos config.",
        endpoint.label());
    return new ArrayList<String>();
  }

  public static String resolveBySqlPort(ChaosBladeEndpoint endpoint, int sqlPort) throws Exception {
    if (sqlPort < 1 || sqlPort > 65535) {
      throw new IllegalArgumentException("invalid sqlPort: " + sqlPort);
    }
    String cmd = buildSqlPortCommand(sqlPort);
    String output = runShell(endpoint, cmd);
    String pid = firstToken(output);
    if (!isValidPid(pid)) {
      throw new IllegalStateException(
          "no process listening on sqlPort=" + sqlPort + " on host " + endpoint.label());
    }
    return pid;
  }

  public static List<String> resolveByProcessCmd(ChaosBladeEndpoint endpoint, String processCmd)
      throws Exception {
    if (processCmd.contains("'")) {
      throw new IllegalArgumentException("processCmd contains unsupported characters");
    }
    String output = runShell(endpoint, "pgrep -f '" + processCmd + "' 2>/dev/null || true");
    List<String> pids = new ArrayList<String>();
    for (String line : output.split("\\R")) {
      String pid = line.trim();
      if (isValidPid(pid)) {
        pids.add(pid);
      }
    }
    if (pids.isEmpty()) {
      throw new IllegalStateException(
          "no process matching processCmd=\"" + processCmd + "\" on host " + endpoint.label());
    }
    return pids;
  }

  /**
   * Resolve LISTEN pid for {@code port}. IoTDB often binds
   * {@code [::ffff:x.x.x.x]:6667}; {@code ss sport = :port} can miss under load,
   * so fall back to plain grep / lsof / fuser (same idea as ha-node {@code hab_port_listening}).
   */
  private static String buildSqlPortCommand(int port) {
    return "port=" + port + "; "
        + "pid=$(ss -ltnp \"sport = :$port\" 2>/dev/null "
        + "| sed -n 's/.*pid=\\([0-9]*\\).*/\\1/p' | head -1); "
        + "if [ -z \"$pid\" ]; then "
        + "pid=$(ss -ltnp 2>/dev/null | grep -E \":$port([[:space:]]|$)\" "
        + "| sed -n 's/.*pid=\\([0-9]*\\).*/\\1/p' | head -1); "
        + "fi; "
        + "if [ -z \"$pid\" ]; then "
        + "pid=$(lsof -tiTCP:$port -sTCP:LISTEN 2>/dev/null | head -1); "
        + "fi; "
        + "if [ -z \"$pid\" ]; then "
        + "pid=$(fuser -n tcp \"$port\" 2>/dev/null | tr -s ' ' '\\n' | grep -E '^[0-9]+$' | head -1); "
        + "fi; "
        // Port is up but pid tools failed — still treat as live for recover verify.
        + "if [ -z \"$pid\" ] && ss -lnt 2>/dev/null | grep -qE \":$port([[:space:]]|$)\"; then "
        + "echo 1; "
        + "elif [ -n \"$pid\" ]; then echo \"$pid\"; fi";
  }

  private static String runShell(ChaosBladeEndpoint endpoint, String shellCommand) throws Exception {
    if (endpoint.isRemote()) {
      return ChaosSshExecutor.captureRemoteShell(endpoint, shellCommand);
    }
    return captureLocalShell(shellCommand);
  }

  private static String captureLocalShell(String shellCommand) throws Exception {
    Process process = new ProcessBuilder("sh", "-c", shellCommand).start();
    String stdout = readStream(process.getInputStream());
    process.waitFor();
    return stdout;
  }

  private static String readStream(java.io.InputStream in) throws Exception {
    StringBuilder sb = new StringBuilder();
    try (BufferedReader reader = new BufferedReader(
        new InputStreamReader(in, StandardCharsets.UTF_8))) {
      String line;
      while ((line = reader.readLine()) != null) {
        if (sb.length() > 0) {
          sb.append('\n');
        }
        sb.append(line);
      }
    }
    return sb.toString();
  }

  private static List<String> singleton(String pid) {
    List<String> list = new ArrayList<String>();
    list.add(pid);
    return list;
  }

  private static String firstToken(String text) {
    if (text == null || text.trim().isEmpty()) {
      return "";
    }
    return text.trim().split("\\s+")[0];
  }

  private static boolean isValidPid(String pid) {
    return pid != null && SAFE_PID.matcher(pid).matches();
  }
}
