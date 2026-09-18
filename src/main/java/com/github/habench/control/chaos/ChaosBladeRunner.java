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
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.control.experiment.ChaosConfig;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public final class ChaosBladeRunner {
  private static final Logger log = LogManager.getLogger(ChaosBladeRunner.class);

  public static final class ExecResult {
    private final int exitCode;
    private final String stdout;
    private final String stderr;
    private final String commandLine;

    public ExecResult(int exitCode, String stdout, String stderr, String commandLine) {
      this.exitCode = exitCode;
      this.stdout = stdout;
      this.stderr = stderr;
      this.commandLine = commandLine;
    }

    public int getExitCode() {
      return exitCode;
    }

    public String getStdout() {
      return stdout;
    }

    public String getStderr() {
      return stderr;
    }

    public String getCommandLine() {
      return commandLine;
    }
  }

  public String create(ChaosBladeEndpoint endpoint, List<String> createArgs) throws Exception {
    List<String> cmd = buildBladeCommand(endpoint, "create", createArgs);
    ExecResult result = exec(cmd);
    log.info("ChaosBlade create [{}]: cmd={} exit={} out={}", endpoint.label(),
        result.getCommandLine(), result.getExitCode(), result.getStdout());
    if (result.getExitCode() != 0) {
      String detail = firstNonEmpty(result.getStdout(), result.getStderr());
      throw new IllegalStateException("chaosblade create failed (exit " + result.getExitCode() + "): "
          + detail + " cmd=" + result.getCommandLine());
    }
    String uid = parseUid(result.getStdout());
    if (uid == null || uid.isEmpty()) {
      throw new IllegalStateException(
          "chaosblade create succeeded but no UID in output: " + result.getStdout());
    }
    // Verify create took effect. Continuous faults (network delay, etc.) stay "Running";
    // one-shot faults (process kill) finish immediately as "Success" — both are OK.
    ExecResult statusResult = status(endpoint, uid);
    String statusOut = statusResult.getStdout();
    if (!isAcceptableCreateStatus(statusOut)) {
      try {
        destroy(endpoint, uid);
      } catch (Exception destroyErr) {
        log.warn("Failed to destroy invalid experiment uid={}: {}", uid, destroyErr.getMessage());
      }
      throw new IllegalStateException(
          "chaosblade experiment uid=" + uid + " did not reach Running/Success after create. "
              + "Status output: " + statusOut);
    }
    log.info("ChaosBlade experiment uid={} accepted on {} (status={})",
        uid, endpoint.label(), parseExperimentStatus(statusOut));
    return uid;
  }

  public String create(ChaosConfig config, List<String> createArgs) throws Exception {
    return create(ChaosBladeEndpoint.fromDefaults(config), createArgs);
  }

  public void destroy(ChaosBladeEndpoint endpoint, String uid) throws Exception {
    if (uid == null || uid.isEmpty()) {
      return;
    }
    List<String> cmd = buildBladeCommand(endpoint, "destroy", singleArgList(uid));
    ExecResult result = exec(cmd);
    log.info("ChaosBlade destroy [{}] uid={} exit={} out={}", endpoint.label(), uid,
        result.getExitCode(), result.getStdout());
    if (result.getExitCode() != 0) {
      log.warn("chaosblade destroy failed (exit {}): {}", result.getExitCode(),
          firstLine(result.getStderr() != null ? result.getStderr() : result.getStdout()));
    }
  }

  public void destroy(ChaosConfig config, String uid) throws Exception {
    destroy(ChaosBladeEndpoint.fromDefaults(config), uid);
  }

  public ExecResult status(ChaosBladeEndpoint endpoint, String uid) throws Exception {
    List<String> cmd = buildBladeCommand(endpoint, "status", singleArgList(uid));
    return exec(cmd);
  }

  public ExecResult status(ChaosConfig config, String uid) throws Exception {
    return status(ChaosBladeEndpoint.fromDefaults(config), uid);
  }

  /**
   * Runs {@code blade version} on the endpoint; used by experiment preflight.
   *
   * @throws IllegalStateException when blade is missing or version command fails
   */
  public ExecResult verifyAvailable(ChaosBladeEndpoint endpoint) throws Exception {
    List<String> cmd = buildBladeCommand(endpoint, "version", new ArrayList<String>());
    ExecResult result = exec(cmd);
    if (result.getExitCode() != 0) {
      throw new IllegalStateException(
          "chaosblade version failed (exit " + result.getExitCode() + "): "
              + firstLine(result.getStderr() != null ? result.getStderr() : result.getStdout()));
    }
    return result;
  }

  private List<String> buildBladeCommand(ChaosBladeEndpoint endpoint, String subcommand,
      List<String> args) {
    if (endpoint.isRemote()) {
      return buildRemoteCommand(endpoint, subcommand, args);
    }
    List<String> cmd = new ArrayList<String>();
    cmd.add(ChaosBladePathResolver.resolveLocalExecutable(endpoint.getBladePath()));
    cmd.add(subcommand);
    cmd.addAll(args);
    return cmd;
  }

  private List<String> buildRemoteCommand(ChaosBladeEndpoint endpoint, String subcommand,
      List<String> args) {
    StringBuilder remote = new StringBuilder();
    remote.append(shellQuote(resolveRemoteBladeExecutable(endpoint))).append(" ").append(subcommand);
    for (String arg : args) {
      remote.append(" ").append(shellQuote(arg));
    }
    List<String> cmd = new ArrayList<String>();
    cmd.add("ssh");
    if (endpoint.getSshPort() > 0 && endpoint.getSshPort() != 22) {
      cmd.add("-p");
      cmd.add(String.valueOf(endpoint.getSshPort()));
    }
    if (endpoint.getSshIdentityFile() != null && !endpoint.getSshIdentityFile().isEmpty()) {
      cmd.add("-i");
      cmd.add(endpoint.getSshIdentityFile());
    }
    cmd.add(endpoint.getSshUser() + "@" + endpoint.getTargetHost());
    cmd.add(remote.toString());
    return cmd;
  }

  private static String resolveRemoteBladeExecutable(ChaosBladeEndpoint endpoint) {
    String configured = endpoint.getBladePath();
    if (ChaosBladePathResolver.isAutoDiscover(configured)) {
      return "blade";
    }
    return configured.trim();
  }

  private ExecResult exec(List<String> command) throws Exception {
    ProcessBuilder pb = new ProcessBuilder(command);
    // Merge stderr into stdout to prevent subprocess buffer deadlock
    pb.redirectErrorStream(true);
    if (!command.isEmpty()) {
      File blade = new File(command.get(0));
      File bladeDir = blade.getParentFile();
      if (bladeDir != null && bladeDir.isDirectory()) {
        pb.directory(bladeDir);
      }
    }
    java.util.Map<String, String> env = pb.environment();
    if (env.get("TMPDIR") == null || env.get("TMPDIR").isEmpty()) {
      String tmp = System.getProperty("java.io.tmpdir");
      if (tmp != null && !tmp.isEmpty()) {
        env.put("TMPDIR", tmp);
      }
    }
    Process process;
    try {
      process = pb.start();
    } catch (IOException e) {
      String blade = command.isEmpty() ? "blade" : command.get(0);
      if (e.getMessage() != null && e.getMessage().contains("error=2")) {
        throw new IllegalStateException(
            "Cannot execute chaosblade at \"" + blade + "\" (file not found). "
                + "Set chaos.bladePath to the full absolute path of the blade binary.",
            e);
      }
      throw e;
    }
    // With redirectErrorStream(true), both stdout and stderr are on input stream
    String output = readStream(process.getInputStream());
    int code = process.waitFor();
    return new ExecResult(code, output, "", String.join(" ", command));
  }

  /**
   * Whether create verification should accept this status payload.
   *
   * <p>{@code Running} — continuous/reversible experiment still active.<br>
   * {@code Success} — one-shot experiment (e.g. {@code process kill}) already completed.
   */
  static boolean isAcceptableCreateStatus(String statusOutput) {
    String status = parseExperimentStatus(statusOutput);
    if (status != null) {
      String normalized = status.trim().toLowerCase();
      return "running".equals(normalized) || "success".equals(normalized);
    }
    if (statusOutput == null || statusOutput.isEmpty()) {
      return false;
    }
    String lower = statusOutput.toLowerCase();
    return lower.contains("\"status\":\"running\"")
        || lower.contains("\"status\":\"success\"")
        || (lower.contains("running") && !lower.contains("error"));
  }

  /** Extracts ChaosBlade experiment {@code Status} from JSON status/create output. */
  static String parseExperimentStatus(String output) {
    if (output == null) {
      return null;
    }
    String trimmed = output.trim();
    if (!trimmed.startsWith("{")) {
      return null;
    }
    try {
      JsonObject json = JsonParser.parseString(trimmed).getAsJsonObject();
      JsonElement result = json.get("result");
      if (result != null && result.isJsonObject()) {
        JsonObject resultObj = result.getAsJsonObject();
        if (resultObj.has("Status")) {
          return resultObj.get("Status").getAsString();
        }
        if (resultObj.has("status")) {
          return resultObj.get("status").getAsString();
        }
      }
      if (json.has("Status")) {
        return json.get("Status").getAsString();
      }
      if (json.has("status") && json.get("status").isJsonPrimitive()) {
        return json.get("status").getAsString();
      }
    } catch (Exception e) {
      log.debug("Failed to parse chaosblade status JSON: {}", e.getMessage());
    }
    return null;
  }

  /**
   * Extracts the experiment UID from chaosblade output.
   *
   * <p>ChaosBlade v1.x returns a plain single-line UID string.
   * ChaosBlade v2.x returns JSON: {@code {"code":200,"success":true,"result":"uid"}}.
   * This method tries JSON first, then falls back to taking the last non-empty line.
   */
  static String parseUid(String output) {
    if (output == null) {
      return null;
    }
    String trimmed = output.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    // Try JSON parsing first (chaosblade v2.x)
    if (trimmed.startsWith("{")) {
      try {
        JsonObject json = JsonParser.parseString(trimmed).getAsJsonObject();
        // Check for error responses
        if (json.has("success") && !json.get("success").getAsBoolean()) {
          String err = json.has("error") ? json.get("error").getAsString() : "unknown error";
          log.warn("ChaosBlade returned error in JSON: {}", err);
          return null;
        }
        // Extract result field (most common for create)
        if (json.has("result")) {
          JsonElement result = json.get("result");
          if (result.isJsonPrimitive()) {
            String val = result.getAsString();
            if (val != null && !val.trim().isEmpty()) {
              return val.trim();
            }
          }
        }
        // Alternative: uid field
        if (json.has("uid")) {
          return json.get("uid").getAsString();
        }
      } catch (Exception e) {
        log.debug("Failed to parse chaosblade JSON output: {}", e.getMessage());
      }
    }
    // Fallback: plain text output (chaosblade v1.x or non-JSON v2.x)
    String[] lines = trimmed.split("\\R");
    for (int i = lines.length - 1; i >= 0; i--) {
      String line = lines[i].trim();
      if (!line.isEmpty()) {
        // Accept only alphanumeric UID-like tokens to avoid picking up log lines
        if (line.matches("[a-fA-F0-9-]+")) {
          return line;
        }
      }
    }
    // Last resort: if no hex token found, return the last non-empty line
    for (int i = lines.length - 1; i >= 0; i--) {
      String line = lines[i].trim();
      if (!line.isEmpty()) {
        return line;
      }
    }
    return null;
  }

  private static String readStream(java.io.InputStream in) throws Exception {
    StringBuilder sb = new StringBuilder();
    try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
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

  private static List<String> singleArgList(String arg) {
    List<String> list = new ArrayList<String>();
    list.add(arg);
    return list;
  }

  private static String shellQuote(String value) {
    if (value == null) {
      return "''";
    }
    return "'" + value.replace("'", "'\"'\"'") + "'";
  }

  private static String firstLine(String text) {
    if (text == null || text.isEmpty()) {
      return "";
    }
    int idx = text.indexOf('\n');
    return idx >= 0 ? text.substring(0, idx) : text;
  }

  private static String firstNonEmpty(String a, String b) {
    if (a != null && !a.trim().isEmpty()) {
      return firstLine(a);
    }
    if (b != null && !b.trim().isEmpty()) {
      return firstLine(b);
    }
    return "";
  }
}
