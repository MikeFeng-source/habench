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

/** Runs a shell command on a remote host via SSH (same options as ChaosBladeRunner). */
public final class ChaosSshExecutor {
  private ChaosSshExecutor() {}

  /** Exit code plus combined stdout/stderr (truncated). */
  public static final class Captured {
    public final int exitCode;
    public final String output;

    public Captured(int exitCode, String output) {
      this.exitCode = exitCode;
      this.output = output != null ? output : "";
    }
  }

  public static int runRemoteShell(ChaosBladeEndpoint endpoint, String remoteCommand) throws Exception {
    return runRemoteShellCaptured(endpoint, remoteCommand).exitCode;
  }

  public static Captured runRemoteShellCaptured(ChaosBladeEndpoint endpoint, String remoteCommand)
      throws Exception {
    List<String> cmd = buildSshCommand(endpoint, remoteCommand);
    ProcessBuilder pb = new ProcessBuilder(cmd);
    pb.redirectErrorStream(true);
    Process process = pb.start();
    String output = readStream(process.getInputStream());
    int code = process.waitFor();
    return new Captured(code, output);
  }

  public static String captureRemoteShell(ChaosBladeEndpoint endpoint, String remoteCommand)
      throws Exception {
    return runRemoteShellCaptured(endpoint, remoteCommand).output;
  }

  /** Local {@code /bin/sh -c} with combined stdout/stderr. */
  public static Captured runLocalShellCaptured(String command, java.io.File workDir) throws Exception {
    ProcessBuilder pb = new ProcessBuilder("/bin/sh", "-c", command);
    if (workDir != null) {
      pb.directory(workDir);
    }
    pb.redirectErrorStream(true);
    Process process = pb.start();
    String output = readStream(process.getInputStream());
    int code = process.waitFor();
    return new Captured(code, output);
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
        if (sb.length() > 8_000) {
          sb.append("\n…(truncated)");
          while (reader.readLine() != null) {
            /* discard so the process does not block on a full pipe */
          }
          break;
        }
      }
    }
    return sb.toString();
  }

  public static List<String> buildSshCommand(ChaosBladeEndpoint endpoint, String remoteCommand) {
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
    cmd.add(remoteCommand);
    return cmd;
  }
}
