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

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Resolves and validates the local chaosblade CLI before ProcessBuilder exec. */
public final class ChaosBladePathResolver {
  private static final Logger log = LogManager.getLogger(ChaosBladePathResolver.class);
  private static final String BINARY_NAME = "blade";
  /** ChaosBlade stores experiment metadata next to the blade binary (see chaosblade data/source.go). */
  public static final String DATA_FILE = "chaosblade.dat";

  private ChaosBladePathResolver() {}

  /**
   * Returns an absolute path to a local {@code blade} executable.
   *
   * <p>When {@code bladePath} is empty, {@code blade}, or {@code auto}, searches:
   * {@code HABENCH_CHAOSBLADE_PATH}, {@code habench.run.dir}/chaosblade,
   * {@code CHAOSBLADE_HOME}, versioned chaosblade dirs, common install paths, and {@code PATH}.
   * Candidates whose directory cannot host {@value #DATA_FILE} are skipped during auto-discovery.
   *
   * @throws IllegalStateException when the binary cannot be found or executed
   */
  public static String resolveLocalExecutable(String bladePath) {
    String configured = bladePath != null ? bladePath.trim() : "";

    if (!isAutoDiscover(configured)) {
      String resolved = resolveExplicit(configured);
      if (resolved != null) {
        requireWritableDataDir(resolved);
        return resolved;
      }
      throw notFound(configured);
    }

    for (String candidate : buildSearchCandidates()) {
      File file = new File(candidate);
      if (file.isFile() && file.canExecute()) {
        if (!isDataDirWritable(file)) {
          log.warn("Skipping chaosblade at {} — directory not writable for {}", candidate, DATA_FILE);
          continue;
        }
        String absolute = file.getAbsolutePath();
        log.info("ChaosBlade auto-discovered blade at {}", absolute);
        return absolute;
      }
    }
    throw notFound("auto");
  }

  /**
   * ChaosBlade opens {@value #DATA_FILE} in the same directory as the {@code blade} binary.
   * Fails fast with remediation hints when that directory (or existing dat file) is read-only.
   */
  public static void requireWritableDataDir(String bladeExecutable) {
    File blade = new File(bladeExecutable);
    File dir = blade.getParentFile();
    if (dir == null || !dir.isDirectory()) {
      throw new IllegalStateException("invalid blade path: " + bladeExecutable);
    }
    File dat = new File(dir, DATA_FILE);
    if (dat.exists() && !dat.canWrite()) {
      throw dataDirNotWritable(dir, dat,
          DATA_FILE + " exists but is not writable (often created by root via sudo)");
    }
    if (!dir.canWrite()) {
      throw dataDirNotWritable(dir, dat, "chaosblade directory is not writable");
    }
    File probe = new File(dir, ".habench-chaosblade-write-test");
    try {
      if (!probe.exists() && !probe.createNewFile()) {
        throw dataDirNotWritable(dir, dat, "cannot create probe file in chaosblade directory");
      }
      if (!probe.canWrite()) {
        throw dataDirNotWritable(dir, dat, "probe file in chaosblade directory is not writable");
      }
    } catch (java.io.IOException e) {
      throw dataDirNotWritable(dir, dat, e.getMessage());
    } finally {
      probe.delete();
    }
  }

  static boolean isDataDirWritable(File bladeExecutable) {
    try {
      requireWritableDataDir(bladeExecutable.getAbsolutePath());
      return true;
    } catch (IllegalStateException e) {
      return false;
    }
  }

  private static IllegalStateException dataDirNotWritable(File dir, File dat, String detail) {
    String install = installChaosBladeScriptPath();
    return new IllegalStateException(
        "chaosblade data directory not writable: " + dir.getAbsolutePath()
            + " (" + detail + "). "
            + "ChaosBlade stores " + DATA_FILE + " beside the blade binary. "
            + "Fix: run " + install
            + ", set chaos.bladePath to that blade, "
            + "or chown/chmod " + dat.getAbsolutePath()
            + " (remove root-owned " + DATA_FILE + " if needed). "
            + "Do not point bladePath at /usr/local/bin unless that directory is writable.");
  }

  public static boolean isAutoDiscover(String bladePath) {
    return bladePath == null
        || bladePath.isEmpty()
        || BINARY_NAME.equals(bladePath)
        || "auto".equalsIgnoreCase(bladePath);
  }

  private static String resolveExplicit(String path) {
    File file = new File(path);
    if (!file.isAbsolute()) {
      String runDir = System.getProperty("habench.run.dir");
      if (runDir != null && !runDir.isEmpty()) {
        File inRun = new File(runDir, path);
        if (inRun.isFile() && inRun.canExecute()) {
          return inRun.getAbsolutePath();
        }
      }
      String userHome = System.getProperty("user.home");
      if (userHome != null && !userHome.isEmpty()) {
        File inHome = new File(userHome, path);
        if (inHome.isFile() && inHome.canExecute()) {
          return inHome.getAbsolutePath();
        }
      }
    }
    if (file.isFile() && file.canExecute()) {
      return file.getAbsolutePath();
    }
    return null;
  }

  private static List<String> buildSearchCandidates() {
    Set<String> ordered = new LinkedHashSet<String>();

    addEnvFile(ordered, "HABENCH_CHAOSBLADE_PATH");

    String runDir = System.getProperty("habench.run.dir");
    if (runDir != null && !runDir.isEmpty()) {
      File run = new File(runDir);
      ordered.add(join(runDir, "chaosblade", BINARY_NAME));
      ordered.add(join(runDir, BINARY_NAME));
      addChaosbladeVersionDirs(ordered, run);
      File parent = run.getParentFile();
      if (parent != null) {
        ordered.add(join(parent.getPath(), "chaosblade", BINARY_NAME));
        addChaosbladeVersionDirs(ordered, parent);
      }
    }

    String chaosHome = firstNonempty(System.getenv("CHAOSBLADE_HOME"), System.getenv("CHAOS_BLADE_HOME"));
    if (chaosHome != null) {
      ordered.add(join(chaosHome, BINARY_NAME));
      ordered.add(join(chaosHome, "bin", BINARY_NAME));
    }

    String userHome = System.getProperty("user.home");
    if (userHome != null && !userHome.isEmpty()) {
      ordered.add(join(userHome, ".chaosblade", BINARY_NAME));
      ordered.add(join(userHome, "chaosblade", BINARY_NAME));
    }

    ordered.add("/opt/chaosblade/blade");
    ordered.add("/usr/local/chaosblade/blade");
    ordered.add("/usr/local/bin/blade");

    addFromPathEnv(ordered);
    return new ArrayList<String>(ordered);
  }

  private static void addChaosbladeVersionDirs(Set<String> candidates, File dir) {
    File[] children = dir.listFiles();
    if (children == null) {
      return;
    }
    for (File child : children) {
      if (child.isDirectory() && child.getName().startsWith("chaosblade")) {
        candidates.add(join(child.getPath(), BINARY_NAME));
      }
    }
  }

  private static void addEnvFile(Set<String> candidates, String envName) {
    String value = System.getenv(envName);
    if (value != null && !value.trim().isEmpty()) {
      candidates.add(value.trim());
    }
  }

  private static void addFromPathEnv(Set<String> candidates) {
    String pathEnv = System.getenv("PATH");
    if (pathEnv == null) {
      return;
    }
    for (String dir : pathEnv.split(File.pathSeparator)) {
      if (dir == null || dir.isEmpty()) {
        continue;
      }
      candidates.add(join(dir, BINARY_NAME));
    }
  }

  private static String firstNonempty(String... values) {
    for (String value : values) {
      if (value != null && !value.trim().isEmpty()) {
        return value.trim();
      }
    }
    return null;
  }

  private static String join(String... parts) {
    if (parts.length == 0) {
      return "";
    }
    StringBuilder sb = new StringBuilder(parts[0]);
    for (int i = 1; i < parts.length; i++) {
      if (!sb.toString().endsWith(File.separator)) {
        sb.append(File.separatorChar);
      }
      sb.append(parts[i]);
    }
    return sb.toString();
  }

  private static IllegalStateException notFound(String bladePath) {
    String installCmd = installChaosBladeScriptPath();
    return new IllegalStateException(
        "blade executable not found (bladePath=\"" + bladePath + "\"). "
            + "Install: " + installCmd + " or set chaos.bladePath to an absolute path.");
  }

  /** Path hint for installChaosBlade.sh (no erroneous ./ prefix on absolute paths). */
  public static String installChaosBladeScriptPath() {
    String runDir = System.getProperty("habench.run.dir");
    if (runDir != null && !runDir.isEmpty()) {
      return runDir + File.separator + "installChaosBlade.sh";
    }
    return "installChaosBlade.sh (in target/run after build)";
  }
}
