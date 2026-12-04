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

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.control.experiment.ChaosConfig;

public final class ChaosOrchestrator {
  private static final Logger log = LogManager.getLogger(ChaosOrchestrator.class);

  private final ChaosBladeRunner bladeRunner = new ChaosBladeRunner();
  private final DockerChaosRunner dockerRunner = new DockerChaosRunner();
  private final DockerClusterManager dockerClusterManager = new DockerClusterManager();

  public ChaosInjectionResult inject(ChaosConfig config) throws Exception {
    return inject(config, Collections.<String>emptySet());
  }

  /**
   * @param avoidHostLabels host labels already injected in this experiment (see
   *     {@link ChaosBladeEndpoint#label()}); used by cyclic runs to prefer unused nodes
   */
  public ChaosInjectionResult inject(ChaosConfig config, Collection<String> avoidHostLabels)
      throws Exception {
    long injectTs = System.currentTimeMillis();
    String mode = config.getMode() != null ? config.getMode().toLowerCase() : "noop";

    switch (mode) {
      case "noop":
        log.info("ChaosOrchestrator noop inject at {}", injectTs);
        return new ChaosInjectionResult(injectTs, null, "noop", "noop", true, "noop inject");

      case "command":
        return injectCommand(config, injectTs);

      case "chaosblade":
        return injectChaosBlade(config, injectTs, avoidHostLabels);

      case "docker":
        return injectDocker(config, injectTs);

      default:
        log.warn("ChaosOrchestrator unknown mode '{}', using noop", mode);
        return new ChaosInjectionResult(injectTs, null, mode, "", false, "unknown mode: " + mode);
    }
  }

  public void destroy(ChaosConfig config, ChaosInjectionResult injection) {
    if (config == null || injection == null || !config.isAutoDestroy()) {
      return;
    }
    String mode = config.getMode() != null ? config.getMode().toLowerCase() : "";
    if ("docker".equals(mode)) {
      try {
        dockerRunner.recover(config, injection);
      } catch (Exception e) {
        log.warn("ChaosOrchestrator docker recover failed: {}", e.getMessage());
      }
      return;
    }
    if (!"chaosblade".equals(mode)) {
      return;
    }
    if (!ChaosScenarioCatalog.isReversible(injection.getScenario())) {
      log.info("ChaosOrchestrator skip destroy for irreversible scenario {}", injection.getScenario());
      return;
    }
    List<ChaosBladeDestroyRef> refs = injection.getBladeDestroyRefs();
    if (!refs.isEmpty()) {
      for (ChaosBladeDestroyRef ref : refs) {
        try {
          bladeRunner.destroy(ref.getEndpoint(), ref.getUid());
          log.info("ChaosOrchestrator destroyed experiment uid={} on {}", ref.getUid(),
              ref.getEndpoint().label());
        } catch (Exception e) {
          log.warn("ChaosOrchestrator destroy failed for uid={}: {}", ref.getUid(), e.getMessage());
        }
      }
      return;
    }
    String uid = injection.getUid();
    if (uid == null || uid.isEmpty()) {
      return;
    }
    for (String oneUid : splitUids(uid)) {
      try {
        bladeRunner.destroy(config, oneUid);
        log.info("ChaosOrchestrator destroyed experiment uid={}", oneUid);
      } catch (Exception e) {
        log.warn("ChaosOrchestrator destroy failed for uid={}: {}", oneUid, e.getMessage());
      }
    }
  }

  private static List<String> splitUids(String uid) {
    List<String> uids = new ArrayList<String>();
    for (String part : uid.split(",")) {
      if (part != null && !part.trim().isEmpty()) {
        uids.add(part.trim());
      }
    }
    return uids;
  }

  public void destroyQuietly(ChaosConfig config, ChaosInjectionResult injection) {
    try {
      destroy(config, injection);
    } catch (Exception e) {
      log.warn("ChaosOrchestrator destroyQuietly: {}", e.getMessage());
    }
  }

  private ChaosInjectionResult injectCommand(ChaosConfig config, long injectTs) throws Exception {
    if (config.getCommand() == null || config.getCommand().trim().isEmpty()) {
      log.warn("ChaosOrchestrator command mode without command, falling back to noop");
      return new ChaosInjectionResult(injectTs, null, "command", "", false, "empty command");
    }
    log.info("ChaosOrchestrator running command: {}", config.getCommand());
    ProcessBuilder pb = new ProcessBuilder("/bin/sh", "-c", config.getCommand());
    pb.inheritIO();
    int code = pb.start().waitFor();
    log.info("ChaosOrchestrator command exit code={}", code);
    boolean ok = code == 0;
    return new ChaosInjectionResult(injectTs, null, "command", config.getCommand(), ok,
        ok ? "command ok" : "command exit " + code);
  }

  public void ensureDockerCluster(ChaosConfig config) throws Exception {
    if (config == null || !config.isDockerMode()) {
      return;
    }
    dockerClusterManager.ensureCluster(config);
  }

  public void stopDockerClusterQuietly(ChaosConfig config) {
    try {
      dockerClusterManager.stopCluster(config);
    } catch (Exception e) {
      log.warn("ChaosOrchestrator stopDockerCluster: {}", e.getMessage());
    }
  }

  private ChaosInjectionResult injectDocker(ChaosConfig config, long injectTs) throws Exception {
    // Cluster is already ensured in PREPARING phase; no need to call ensureCluster again
    return dockerRunner.inject(config, injectTs);
  }

  private ChaosInjectionResult injectChaosBlade(ChaosConfig config, long injectTs,
      Collection<String> avoidHostLabels) throws Exception {
    List<ChaosBladeInjectionJob> jobs = ChaosBladePlanResolver.resolveJobs(config, avoidHostLabels);
    ChaosBladePlanResolver.validateJobs(jobs);

    if (jobs.isEmpty()) {
      throw new IllegalStateException("no chaosblade injection jobs resolved from config");
    }

    String scenario = config.getScenario() != null ? config.getScenario() : "custom";
    List<String> uids = new ArrayList<String>();
    List<ChaosBladeDestroyRef> destroyRefs = new ArrayList<ChaosBladeDestroyRef>();
    StringBuilder cmdPreview = new StringBuilder();

    for (ChaosBladeInjectionJob job : jobs) {
      ChaosBladeEndpoint endpoint = job.getEndpoint();
      String line;
      String uid;
      if (job.hasInjectCommand()) {
        String inject = expandInjectCommand(job);
        line = "ssh-inject: " + inject;
        log.info("ChaosOrchestrator remote inject bladeTarget={} host={} cmd={}",
            endpoint.isRemote() ? "remote" : "local", endpoint.label(), inject);
        runInjectCommand(endpoint, inject);
        uid = "ssh-inject-" + Long.toHexString(System.currentTimeMillis());
      } else {
        if (!endpoint.isRemote()) {
          ChaosBladePathResolver.resolveLocalExecutable(endpoint.getBladePath());
        }
        List<String> createArgs = ChaosScenarioCatalog.buildScenarioArgsForJob(config, job);
        line = endpoint.getBladePath() + " create " + String.join(" ", createArgs);
        log.info("ChaosOrchestrator chaosblade scenario={} bladeTarget={} host={} cmd={}",
            scenario, endpoint.isRemote() ? "remote" : "local", endpoint.label(), line);
        uid = bladeRunner.create(endpoint, createArgs);
      }
      if (cmdPreview.length() > 0) {
        cmdPreview.append("; ");
      }
      cmdPreview.append("[").append(endpoint.label()).append("] ").append(line);
      uids.add(uid);
      destroyRefs.add(new ChaosBladeDestroyRef(uid, endpoint, job.getRecoverCommand(),
          job.getSqlPort(), job.getProcessCmd()));
    }

    String uidJoined = String.join(",", uids);
    String message = uids.size() > 1
        ? "chaosblade uids=" + uidJoined + " (" + uids.size() + " experiments)"
        : "chaosblade uid=" + uidJoined;
    return new ChaosInjectionResult(injectTs, uidJoined, scenario, cmdPreview.toString(), true,
        message, destroyRefs);
  }

  private static String expandInjectCommand(ChaosBladeInjectionJob job) {
    ChaosBladeEndpoint ep = job.getEndpoint();
    String host = ep.getTargetHost() != null ? ep.getTargetHost() : "";
    String processName = ep.getProcessName() != null ? ep.getProcessName() : "";
    return job.getInjectCommand().trim()
        .replace("{host}", host)
        .replace("{targetHost}", host)
        .replace("{sqlPort}", String.valueOf(job.getSqlPort()))
        .replace("{processName}", processName);
  }

  private static void runInjectCommand(ChaosBladeEndpoint endpoint, String command) throws Exception {
    int code;
    if (endpoint.isRemote()) {
      code = ChaosSshExecutor.runRemoteShell(endpoint, command);
    } else {
      ProcessBuilder pb = new ProcessBuilder("/bin/sh", "-c", command);
      String runDir = System.getProperty("habench.run.dir");
      if (runDir != null && !runDir.isEmpty()) {
        pb.directory(new java.io.File(runDir));
      }
      code = pb.start().waitFor();
    }
    if (code != 0) {
      throw new IllegalStateException(
          "injectCommand failed (exit " + code + ") on " + endpoint.label() + ": " + command);
    }
    log.info("injectCommand ok on {}: {}", endpoint.label(), command);
  }
}
