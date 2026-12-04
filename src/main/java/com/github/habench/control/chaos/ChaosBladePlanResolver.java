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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.control.experiment.ChaosBladeTarget;
import com.github.habench.control.experiment.ChaosConfig;

public final class ChaosBladePlanResolver {
  private static final Logger log = LogManager.getLogger(ChaosBladePlanResolver.class);

  private ChaosBladePlanResolver() {}

  /**
   * Jobs to execute at fault-inject time. When {@code chaos.bladeTargets} lists multiple hosts
   * and {@code targetSelection} is {@code random} (default), picks one host (and one PID if several
   * are listed on that host).
   */
  public static List<ChaosBladeInjectionJob> resolveJobs(ChaosConfig config) throws Exception {
    return resolveJobs(config, Collections.<String>emptySet());
  }

  /**
   * Like {@link #resolveJobs(ChaosConfig)}, but prefers hosts whose {@link ChaosBladeEndpoint#label()}
   * is not already in {@code avoidHostLabels} (same-experiment anti-repeat). When every candidate is
   * avoided, falls back to the full list so later cycles can still inject.
   */
  public static List<ChaosBladeInjectionJob> resolveJobs(ChaosConfig config,
      Collection<String> avoidHostLabels) throws Exception {
    if (isRandomSelection(config)) {
      if (config.getBladeTargets() != null && config.getBladeTargets().size() > 1) {
        return pickOneTargetJob(config, avoidHostLabels);
      }
      return pickOneJobOnDefaultEndpoint(config);
    }
    return resolveAllJobs(config);
  }

  /** All injection jobs implied by config (used for preflight on every candidate node). */
  public static List<ChaosBladeInjectionJob> resolveAllJobs(ChaosConfig config) throws Exception {
    String scenario = normalizeScenario(config);
    List<ChaosBladeInjectionJob> jobs = new ArrayList<ChaosBladeInjectionJob>();
    if (config.getBladeTargets() != null && !config.getBladeTargets().isEmpty()) {
      for (ChaosBladeTarget target : config.getBladeTargets()) {
        ChaosBladeEndpoint endpoint = ChaosBladeEndpoint.merge(config, target);
        appendJobs(jobs, endpoint, livePids(config, target, endpoint), scenario, target);
      }
      return jobs;
    }
    appendJobs(jobs, ChaosBladeEndpoint.fromDefaults(config), livePids(config, null, null), scenario,
        null);
    return jobs;
  }

  private static List<ChaosBladeInjectionJob> pickOneTargetJob(ChaosConfig config,
      Collection<String> avoidHostLabels) throws Exception {
    List<ChaosBladeTarget> targets = config.getBladeTargets();
    Set<String> avoid = normalizeAvoidLabels(avoidHostLabels);
    List<ChaosBladeTarget> pool = new ArrayList<ChaosBladeTarget>();
    for (ChaosBladeTarget target : targets) {
      String label = ChaosBladeEndpoint.merge(config, target).label();
      if (!avoid.contains(label)) {
        pool.add(target);
      }
    }
    boolean exhaustedAvoid = pool.isEmpty();
    if (exhaustedAvoid) {
      pool.addAll(targets);
      log.info("ChaosBlade host-avoidance exhausted ({} already used); picking from all {} hosts",
          avoid.size(), targets.size());
    }
    ChaosBladeTarget chosen = pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
    ChaosBladeEndpoint endpoint = ChaosBladeEndpoint.merge(config, chosen);
    String scenario = normalizeScenario(config);
    List<String> pids = livePids(config, chosen, endpoint);
    List<ChaosBladeInjectionJob> jobs = new ArrayList<ChaosBladeInjectionJob>();
    if (!pids.isEmpty() && ChaosScenarioCatalog.isProcessPidScenario(scenario)) {
      String pid = pids.get(ThreadLocalRandom.current().nextInt(pids.size()));
      jobs.add(newJob(endpoint, pid, chosen));
      log.info("ChaosBlade random target pick: host={} pid={} (pool={} of {}, avoided={})",
          endpoint.label(), pid, pool.size(), targets.size(), avoid.size());
    } else {
      appendJobs(jobs, endpoint, pids, scenario, chosen);
      log.info("ChaosBlade random target pick: host={} (pool={} of {}, avoided={})",
          endpoint.label(), pool.size(), targets.size(), avoid.size());
    }
    return jobs;
  }

  private static Set<String> normalizeAvoidLabels(Collection<String> avoidHostLabels) {
    if (avoidHostLabels == null || avoidHostLabels.isEmpty()) {
      return Collections.emptySet();
    }
    Set<String> avoid = new HashSet<String>();
    for (String label : avoidHostLabels) {
      if (label != null && !label.trim().isEmpty()) {
        avoid.add(label.trim());
      }
    }
    return avoid;
  }

  private static List<ChaosBladeInjectionJob> pickOneJobOnDefaultEndpoint(ChaosConfig config)
      throws Exception {
    ChaosBladeEndpoint endpoint = ChaosBladeEndpoint.fromDefaults(config);
    List<String> pids = livePids(config, null, endpoint);
    String scenario = normalizeScenario(config);
    List<ChaosBladeInjectionJob> jobs = new ArrayList<ChaosBladeInjectionJob>();
    if (!pids.isEmpty() && ChaosScenarioCatalog.isProcessPidScenario(scenario) && pids.size() > 1) {
      String pid = pids.get(ThreadLocalRandom.current().nextInt(pids.size()));
      jobs.add(newJob(endpoint, pid, null));
      log.info("ChaosBlade random PID pick: host={} pid={} (from {} PIDs on one host)",
          endpoint.label(), pid, pids.size());
      return jobs;
    }
    appendJobs(jobs, endpoint, pids, scenario, null);
    return jobs;
  }

  private static boolean isRandomSelection(ChaosConfig config) {
    String selection = config.getTargetSelection();
    if (selection == null || selection.trim().isEmpty()) {
      return true;
    }
    return "random".equalsIgnoreCase(selection.trim());
  }

  public static void validateJobs(List<ChaosBladeInjectionJob> jobs) {
    for (ChaosBladeInjectionJob job : jobs) {
      ChaosBladeEndpoint ep = job.getEndpoint();
      if (ep.isRemote() && (ep.getTargetHost() == null || ep.getTargetHost().trim().isEmpty())) {
        throw new IllegalArgumentException(
            "chaos blade remote target requires targetHost (bladeTargets or chaos.targetHost)");
      }
    }
  }

  private static void appendJobs(List<ChaosBladeInjectionJob> jobs, ChaosBladeEndpoint endpoint,
      List<String> pids, String scenario, ChaosBladeTarget target) {
    if (!pids.isEmpty() && ChaosScenarioCatalog.isProcessPidScenario(scenario)) {
      for (String pid : pids) {
        jobs.add(newJob(endpoint, pid, target));
      }
    } else {
      jobs.add(newJob(endpoint, null, target));
    }
  }

  private static ChaosBladeInjectionJob newJob(ChaosBladeEndpoint endpoint, String pid,
      ChaosBladeTarget target) {
    String recover = target != null && target.getRecoverCommand() != null
        ? target.getRecoverCommand() : "";
    String inject = target != null && target.getInjectCommand() != null
        ? target.getInjectCommand() : "";
    int sqlPort = target != null ? target.getSqlPort() : 0;
    String processCmd = target != null && target.getProcessCmd() != null
        ? target.getProcessCmd() : "";
    return new ChaosBladeInjectionJob(endpoint, pid, recover, inject, sqlPort, processCmd);
  }

  private static String normalizeScenario(ChaosConfig config) {
    return config.getScenario() != null ? config.getScenario().trim().toLowerCase() : "";
  }

  private static List<String> livePids(ChaosConfig config, ChaosBladeTarget target,
      ChaosBladeEndpoint endpoint) throws Exception {
    // systemctl / custom injectCommand paths do not need a ChaosBlade PID; skip host PID probe.
    if (target != null && target.getInjectCommand() != null
        && !target.getInjectCommand().trim().isEmpty()) {
      return new ArrayList<String>();
    }
    int sqlPort = 0;
    String processCmd = "";
    List<String> staticPids;
    String processName = "";
    if (target != null) {
      sqlPort = target.getSqlPort();
      processCmd = target.getProcessCmd();
      staticPids = target.resolveProcessIds();
      processName = target.getProcessName();
    } else {
      staticPids = config.resolveProcessIds();
      processCmd = config.getProcessCmd();
      processName = config.getProcessName();
    }
    ChaosBladeEndpoint ep = endpoint != null ? endpoint
        : (target != null ? ChaosBladeEndpoint.merge(config, target)
            : ChaosBladeEndpoint.fromDefaults(config));
    if ((processName == null || processName.trim().isEmpty()) && ep != null) {
      processName = ep.getProcessName();
    }
    return ChaosProcessPidResolver.resolvePids(ep, sqlPort, processCmd, staticPids, processName);
  }
}
