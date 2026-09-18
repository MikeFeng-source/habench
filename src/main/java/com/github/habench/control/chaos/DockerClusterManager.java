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
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.control.experiment.ChaosConfig;

public final class DockerClusterManager {
  private static final Logger log = LogManager.getLogger(DockerClusterManager.class);

  public void ensureCluster(ChaosConfig config) throws Exception {
    if (config == null || !config.isAutoStartCluster()) {
      return;
    }
    String composeFile = resolveComposeFile(config);
    if (isClusterReady(config)) {
      log.info("DockerClusterManager cluster already ready on port {}", config.getSqlPortBase());
      return;
    }

    List<String> up = DockerExec.composeCommand(composeFile, config.getDockerProjectName());
    up.add("up");
    up.add("-d");
    DockerExec.Result upResult = DockerExec.run(up, config.getClusterReadyTimeoutSec());
    if (!upResult.isSuccess()) {
      throw new IllegalStateException("docker compose up failed: " + upResult.getStderr()
          + upResult.getStdout());
    }

    waitForSqlPorts(config);
    initClusterIfNeeded(config);
    log.info("DockerClusterManager cluster ready (compose={})", composeFile);
  }

  public void stopCluster(ChaosConfig config) throws Exception {
    if (config == null || !config.isAutoStopCluster()) {
      return;
    }
    String composeFile = resolveComposeFile(config);
    List<String> down = DockerExec.composeCommand(composeFile, config.getDockerProjectName());
    down.add("down");
    down.add("-v");
    DockerExec.Result result = DockerExec.run(down, 120L);
    if (!result.isSuccess()) {
      log.warn("DockerClusterManager compose down: {}", result.getStderr());
    }
  }

  public boolean isClusterReady(ChaosConfig config) {
    int base = config.getSqlPortBase() > 0 ? config.getSqlPortBase() : 5432;
    for (int i = 0; i < 3; i++) {
      if (!isPortOpen("127.0.0.1", base + i)) {
        return false;
      }
    }
    return containerRunning(nodeName(config, 1))
        && containerRunning(nodeName(config, 2))
        && containerRunning(nodeName(config, 3));
  }

  private void initClusterIfNeeded(ChaosConfig config) throws Exception {
    String initBin = config.getDockerInitBinary();
    if (initBin == null || initBin.trim().isEmpty()) {
      // PostgreSQL sample and other images that need no vendor cluster init.
      return;
    }
    String node1 = nodeName(config, 1);
    List<String> init = DockerExec.dockerCommand();
    init.add("exec");
    init.add(node1);
    init.add(initBin.trim());
    init.add("init");
    init.add("--insecure");
    init.add("--host=" + node1 + ":26257");
    DockerExec.Result result = DockerExec.run(init, 60L);
    if (!result.isSuccess()) {
      String combined = result.getStdout() + result.getStderr();
      if (combined.contains("cluster has already been initialized")
          || combined.contains("already initialized")) {
        log.info("DockerClusterManager cluster already initialized");
        return;
      }
      log.warn("DockerClusterManager init returned {}: {}", result.getExitCode(), combined);
    }
  }

  private void waitForSqlPorts(ChaosConfig config) throws InterruptedException {
    int base = config.getSqlPortBase() > 0 ? config.getSqlPortBase() : 5432;
    long deadline = System.currentTimeMillis() + config.getClusterReadyTimeoutSec() * 1000L;
    while (System.currentTimeMillis() < deadline) {
      boolean ready = true;
      for (int i = 0; i < 3; i++) {
        if (!isPortOpen("127.0.0.1", base + i)) {
          ready = false;
          break;
        }
      }
      if (ready) {
        return;
      }
      Thread.sleep(2000L);
      if (Thread.currentThread().isInterrupted()) {
        throw new InterruptedException("docker cluster SQL port wait cancelled");
      }
    }
    throw new IllegalStateException("docker cluster SQL ports not ready on "
        + base + "-" + (base + 2));
  }

  private static boolean isPortOpen(String host, int port) {
    try (Socket socket = new Socket(host, port)) {
      return true;
    } catch (Exception e) {
      return false;
    }
  }

  private static boolean containerRunning(String name) {
    try {
      List<String> cmd = DockerExec.dockerCommand();
      cmd.add("inspect");
      cmd.add("-f");
      cmd.add("{{.State.Running}}");
      cmd.add(name);
      DockerExec.Result result = DockerExec.run(cmd, 15L);
      return result.isSuccess() && "true".equalsIgnoreCase(result.getStdout().trim());
    } catch (Exception e) {
      return false;
    }
  }

  static String nodeName(ChaosConfig config, int index) {
    String prefix = config.getContainerPrefix() != null ? config.getContainerPrefix()
        : "habench-db";
    return prefix + "-node" + index;
  }

  static String resolveComposeFile(ChaosConfig config) throws Exception {
    String path = config.getDockerComposeFile();
    if (path == null || path.trim().isEmpty()) {
      path = "deploy/docker/docker-compose.sample-3node.yml";
    }
    File file = new File(path);
    if (file.isFile()) {
      return file.getAbsolutePath();
    }
    String runDir = System.getProperty("habench.run.dir");
    if (runDir != null) {
      File inRun = new File(runDir, path);
      if (inRun.isFile()) {
        return inRun.getAbsolutePath();
      }
    }
    File cwd = new File(System.getProperty("user.dir"));
    for (int up = 0; up <= 4 && cwd != null; up++) {
      File candidate = new File(cwd, path);
      if (candidate.isFile()) {
        return candidate.getAbsolutePath();
      }
      cwd = cwd.getParentFile();
    }
    throw new IllegalStateException("docker compose file not found: " + path);
  }
}
