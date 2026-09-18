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
import java.util.concurrent.TimeUnit;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class DockerExec {
  private static final Logger log = LogManager.getLogger(DockerExec.class);

  private DockerExec() {}

  public static final class Result {
    private final int exitCode;
    private final String stdout;
    private final String stderr;

    public Result(int exitCode, String stdout, String stderr) {
      this.exitCode = exitCode;
      this.stdout = stdout;
      this.stderr = stderr;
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

    public boolean isSuccess() {
      return exitCode == 0;
    }
  }

  public static Result run(List<String> command, long timeoutSec) throws Exception {
    ProcessBuilder pb = new ProcessBuilder(command);
    // Merge stderr into stdout to prevent subprocess buffer deadlock
    pb.redirectErrorStream(true);
    log.info("DockerExec: {}", String.join(" ", command));
    Process process = pb.start();

    // With redirectErrorStream(true), only need to drain one stream
    String output = drainAndCollect(process.getInputStream());
    boolean finished = process.waitFor(timeoutSec, TimeUnit.SECONDS);
    if (!finished) {
      process.destroyForcibly();
      throw new IllegalStateException("docker command timed out after " + timeoutSec + "s: "
          + String.join(" ", command));
    }
    return new Result(process.exitValue(), output.trim(), "");
  }

  private static String drainAndCollect(java.io.InputStream in) throws Exception {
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

  public static Result run(List<String> command) throws Exception {
    return run(command, 300L);
  }

  public static List<String> dockerCommand() {
    List<String> cmd = new ArrayList<String>();
    cmd.add("docker");
    return cmd;
  }

  public static List<String> composeCommand(String composeFile, String projectName) {
    List<String> cmd = dockerCommand();
    cmd.add("compose");
    if (composeFile != null && !composeFile.isEmpty()) {
      cmd.add("-f");
      cmd.add(composeFile);
    }
    if (projectName != null && !projectName.isEmpty()) {
      cmd.add("-p");
      cmd.add(projectName);
    }
    return cmd;
  }

}
