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
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.github.habench.control.experiment.ChaosConfig;

/**
 * Predefined ChaosBlade scenarios from ARCHITECTURE.md section 4.5.
 */
public final class ChaosScenarioCatalog {
  private ChaosScenarioCatalog() {}

  public static List<Map<String, Object>> listForApi() {
    List<Map<String, Object>> list = new ArrayList<Map<String, Object>>();
    addScenario(list, "kill-db-process", "杀死数据库进程（按名称或 PID）", false);
    addScenario(list, "kill-process-by-pid", "按 PID 杀进程（支持多个）", false);
    addScenario(list, "kill-process-by-cmd", "按命令行匹配杀进程", false);
    addScenario(list, "process-stop", "暂停进程（SIGSTOP，可恢复）", true);
    addScenario(list, "network-delay", "网络延迟", true);
    addScenario(list, "network-loss", "网络丢包", true);
    addScenario(list, "network-drop", "丢弃指定端口流量", true);
    addScenario(list, "network-occupy", "占用端口", true);
    addScenario(list, "cpu-fullload", "CPU 满载", true);
    return list;
  }

  private static void addScenario(List<Map<String, Object>> list, String id, String label,
      boolean reversible) {
    Map<String, Object> item = new LinkedHashMap<String, Object>();
    item.put("id", id);
    item.put("label", label);
    item.put("reversible", reversible);
    list.add(item);
  }

  /**
   * One or more {@code blade create} argument lists. Multiple PIDs produce one experiment per PID.
   */
  public static List<List<String>> buildCreateArgBatches(ChaosConfig config) {
    if (config.getCreateArgs() != null && !config.getCreateArgs().isEmpty()) {
      return Collections.singletonList(buildCreateArgs(config));
    }

    String scenario = normalizeScenario(config);
    List<String> pids = config.resolveProcessIds();
    if (!pids.isEmpty() && isProcessPidScenario(scenario)) {
      List<List<String>> batches = new ArrayList<List<String>>();
      for (String pid : pids) {
        batches.add(buildScenarioArgs(config, scenario, pid, null, 0));
      }
      return batches;
    }
    return Collections.singletonList(buildScenarioArgs(config, scenario, null, null, 0));
  }

  public static List<String> buildScenarioArgsForJob(ChaosConfig config, ChaosBladeInjectionJob job) {
    return buildScenarioArgs(config, normalizeScenario(config), job.getPid(),
        job.getEndpoint().getProcessName(), job.getSqlPort());
  }

  public static List<String> buildCreateArgs(ChaosConfig config) {
    if (config.getCreateArgs() != null && !config.getCreateArgs().isEmpty()) {
      List<String> args = new ArrayList<String>(config.getCreateArgs());
      appendTimeout(args, config);
      appendExtraParams(args, config.getParams());
      return args;
    }
    return buildScenarioArgs(config, normalizeScenario(config), null, null, 0);
  }

  public static boolean isReversible(String scenario) {
    if (scenario == null) {
      return true;
    }
    switch (scenario.toLowerCase()) {
      case "kill-db-process":
      case "kill-process-by-cmd":
      case "kill-process-by-pid":
        return false;
      default:
        return true;
    }
  }

  public static boolean isProcessPidScenario(String scenario) {
    return "kill-db-process".equals(scenario)
        || "kill-process-by-pid".equals(scenario)
        || "process-stop".equals(scenario);
  }

  private static List<String> buildScenarioArgs(ChaosConfig config, String scenario, String pid,
      String processNameOverride) {
    return buildScenarioArgs(config, scenario, pid, processNameOverride, 0);
  }

  private static List<String> buildScenarioArgs(ChaosConfig config, String scenario, String pid,
      String processNameOverride, int sqlPort) {
    List<String> args = new ArrayList<String>();

    switch (scenario) {
      case "kill-db-process":
        args.add("process");
        args.add("kill");
        addProcessTarget(args, config, pid, processNameOverride, sqlPort);
        addMatcher(args, "--signal", config.getSignal(), "9");
        break;

      case "kill-process-by-pid":
        args.add("process");
        args.add("kill");
        // ChaosBlade 1.3.x has no --pid; prefer --local-port / --process / --process-cmd.
        addProcessTarget(args, config, pid, processNameOverride, sqlPort);
        if (!args.contains("--local-port") && !args.contains("--process")
            && !args.contains("--process-cmd")) {
          require(pid != null ? pid : config.getProcessId(),
              "processId/sqlPort/processName required for kill-process-by-pid");
        }
        addMatcher(args, "--signal", config.getSignal(), "9");
        break;

      case "kill-process-by-cmd":
        args.add("process");
        args.add("kill");
        require(config.getProcessCmd(), "processCmd required for kill-process-by-cmd");
        addMatcher(args, "--process-cmd", config.getProcessCmd(), null);
        addMatcher(args, "--signal", config.getSignal(), "9");
        break;

      case "process-stop":
        args.add("process");
        args.add("stop");
        addProcessTarget(args, config, pid, processNameOverride, sqlPort);
        break;

      case "network-delay":
        args.add("network");
        args.add("delay");
        addMatcher(args, "--interface", config.getNetworkInterface(), "eth0");
        addMatcher(args, "--time", config.getDelayTimeMs(), "3000");
        addOptional(args, "--offset", config.getDelayOffsetMs());
        addOptional(args, "--destination-ip", config.getDestinationIp());
        addOptional(args, "--local-port", config.getLocalPort());
        addOptional(args, "--remote-port", config.getRemotePort());
        break;

      case "network-loss":
        args.add("network");
        args.add("loss");
        addMatcher(args, "--interface", config.getNetworkInterface(), "eth0");
        addMatcher(args, "--percent", config.getLossPercent(), "100");
        addOptional(args, "--destination-ip", config.getDestinationIp());
        addOptional(args, "--local-port", config.getLocalPort());
        break;

      case "network-drop":
        args.add("network");
        args.add("drop");
        require(config.getLocalPort(), "localPort required for network-drop");
        addMatcher(args, "--local-port", config.getLocalPort(), null);
        addOptional(args, "--destination-ip", config.getDestinationIp());
        addOptional(args, "--remote-port", config.getRemotePort());
        break;

      case "network-occupy":
        args.add("network");
        args.add("occupy");
        require(config.getLocalPort(), "localPort required for network-occupy");
        addMatcher(args, "--port", config.getLocalPort(), null);
        break;

      case "cpu-fullload":
        args.add("cpu");
        args.add("fullload");
        addMatcher(args, "--cpu-percent", config.getCpuPercent(), "80");
        break;

      default:
        throw new IllegalArgumentException("unsupported chaos scenario: " + scenario
            + " (use createArgs for custom blade create parameters)");
    }

    appendTimeout(args, config);
    appendExtraParams(args, config.getParams());
    return args;
  }

  private static String normalizeScenario(ChaosConfig config) {
    return config.getScenario() != null ? config.getScenario().trim().toLowerCase() : "";
  }

  private static void appendTimeout(List<String> args, ChaosConfig config) {
    if (config.getDurationSec() > 0) {
      args.add("--timeout");
      args.add(String.valueOf(config.getDurationSec()));
    }
  }

  private static void appendExtraParams(List<String> args, Map<String, String> params) {
    if (params == null) {
      return;
    }
    for (Map.Entry<String, String> entry : params.entrySet()) {
      String key = entry.getKey();
      if (key == null || key.isEmpty()) {
        continue;
      }
      String flag = key.startsWith("--") ? key : "--" + key;
      args.add(flag);
      if (entry.getValue() != null && !entry.getValue().isEmpty()) {
        args.add(entry.getValue());
      }
    }
  }

  /**
   * ChaosBlade 1.3.x process kill matchers: {@code --local-port}, {@code --process},
   * {@code --process-cmd}. There is no {@code --pid} flag.
   */
  private static void addProcessTarget(List<String> args, ChaosConfig config, String pid,
      String processNameOverride, int sqlPort) {
    if (sqlPort > 0) {
      addMatcher(args, "--local-port", String.valueOf(sqlPort), null);
      return;
    }
    String name = processNameOverride != null && !processNameOverride.isEmpty()
        ? processNameOverride
        : config.getProcessName();
    if (name != null && !name.trim().isEmpty()) {
      addMatcher(args, "--process", name.trim(), null);
      return;
    }
    String cmd = config.getProcessCmd();
    if (cmd != null && !cmd.trim().isEmpty()) {
      addMatcher(args, "--process-cmd", cmd.trim(), null);
      return;
    }
    // Last resort: older blades / docs mention --pid; 1.3 rejects it. Prefer process identity.
    if (pid != null && !pid.isEmpty()) {
      throw new IllegalArgumentException(
          "ChaosBlade process kill needs --local-port / --process / --process-cmd "
              + "(resolved OS pid=" + pid + " cannot be passed as --pid on ChaosBlade 1.3.x)");
    }
    if (config.getProcessId() != null && !config.getProcessId().trim().isEmpty()) {
      throw new IllegalArgumentException(
          "chaos.processId is not supported by ChaosBlade 1.3.x; set sqlPort or processName");
    }
  }

  private static void addMatcher(List<String> args, String flag, String value, String defaultValue) {
    String v = value != null && !value.isEmpty() ? value : defaultValue;
    if (v == null || v.isEmpty()) {
      return;
    }
    args.add(flag);
    args.add(v);
  }

  private static void addOptional(List<String> args, String flag, String value) {
    if (value != null && !value.isEmpty()) {
      args.add(flag);
      args.add(value);
    }
  }

  private static void require(String value, String message) {
    if (value == null || value.trim().isEmpty()) {
      throw new IllegalArgumentException(message);
    }
  }
}
