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

package com.github.habench.control.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import com.github.habench.ui.UiServerConfig;

/**
 * Resolves experiment YAML paths inside a sandbox root (phase-1 hardening).
 *
 * <p>Root resolution order:
 * <ol>
 *   <li>{@code HABENCH_EXPERIMENT_ROOT}</li>
 *   <li>{@code habench.run.dir} system property</li>
 *   <li>{@code user.dir}</li>
 * </ol>
 */
public final class ExperimentPathResolver {
  private ExperimentPathResolver() {}

  public static Path resolveRoot() {
    String env = System.getenv(UiServerConfig.ENV_EXPERIMENT_ROOT);
    if (env != null && !env.trim().isEmpty()) {
      return Paths.get(env.trim()).toAbsolutePath().normalize();
    }
    String runDir = System.getProperty("habench.run.dir");
    if (runDir != null && !runDir.trim().isEmpty()) {
      return Paths.get(runDir.trim()).toAbsolutePath().normalize();
    }
    return Paths.get(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
  }

  /**
   * Resolves a user-supplied path to a readable {@code .yaml}/{@code .yml} file under root.
   *
   * @throws IOException if the path escapes the sandbox or is not a yaml file
   */
  public static Path resolveExperimentFile(String userPath) throws IOException {
    return resolveExperimentFile(userPath, resolveRoot());
  }

  public static Path resolveExperimentFile(String userPath, Path root) throws IOException {
    if (userPath == null || userPath.trim().isEmpty()) {
      throw new IOException("experiment file path is empty");
    }
    String raw = userPath.trim();
    if (raw.indexOf('\0') >= 0) {
      throw new IOException("experiment file path contains NUL");
    }

    Path rootAbs = root.toAbsolutePath().normalize();
    Path candidate = Paths.get(raw);
    if (!candidate.isAbsolute()) {
      candidate = rootAbs.resolve(candidate);
    }
    candidate = candidate.toAbsolutePath().normalize();

    if (!candidate.startsWith(rootAbs)) {
      throw new IOException("experiment file outside sandbox root: " + rootAbs
          + " (refusing " + candidate + ")");
    }

    String name = candidate.getFileName() != null ? candidate.getFileName().toString() : "";
    String lower = name.toLowerCase();
    if (!lower.endsWith(".yaml") && !lower.endsWith(".yml")) {
      throw new IOException("experiment file must end with .yaml or .yml: " + name);
    }
    if (!Files.isRegularFile(candidate)) {
      throw new IOException("experiment file not found under sandbox: " + candidate);
    }
    return candidate;
  }

  /** Relativize an existing file path for UI submission when it lies under root. */
  public static String toSandboxRelative(Path file, Path root) throws IOException {
    Path rootAbs = root.toAbsolutePath().normalize();
    Path fileAbs = file.toAbsolutePath().normalize();
    if (!fileAbs.startsWith(rootAbs)) {
      throw new IOException("file is outside experiment root " + rootAbs + ": " + fileAbs);
    }
    return rootAbs.relativize(fileAbs).toString().replace('\\', '/');
  }
}
