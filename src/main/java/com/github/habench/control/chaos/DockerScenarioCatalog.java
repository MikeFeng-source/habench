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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.github.habench.control.experiment.ChaosConfig;

public final class DockerScenarioCatalog {
  private DockerScenarioCatalog() {}

  public static List<Map<String, Object>> listForApi() {
    List<Map<String, Object>> list = new ArrayList<Map<String, Object>>();
    add(list, "docker-kill-container", "杀死容器（docker kill，需 docker start 恢复）", false);
    add(list, "docker-stop-container", "停止容器（docker stop，可 docker start 恢复）", true);
    add(list, "docker-pause-container", "暂停容器（docker pause/unpause）", true);
    add(list, "docker-network-disconnect", "断开容器网络（可 reconnect）", true);
    return list;
  }

  private static void add(List<Map<String, Object>> list, String id, String label,
      boolean reversible) {
    Map<String, Object> item = new LinkedHashMap<String, Object>();
    item.put("id", id);
    item.put("label", label);
    item.put("reversible", reversible);
    list.add(item);
  }

  public static boolean isReversible(String scenario) {
    if (scenario == null) {
      return true;
    }
    switch (scenario.toLowerCase()) {
      case "docker-kill-container":
        return false;
      default:
        return true;
    }
  }

  public static String resolveTargetContainer(ChaosConfig config) {
    if (config.getTargetContainer() != null && !config.getTargetContainer().trim().isEmpty()) {
      return config.getTargetContainer().trim();
    }
    String prefix = config.getContainerPrefix() != null ? config.getContainerPrefix() : "habench-db";
    return prefix + "-node1";
  }

  public static String resolveNetworkName(ChaosConfig config) {
    if (config.getDockerNetwork() != null && !config.getDockerNetwork().trim().isEmpty()) {
      return config.getDockerNetwork().trim();
    }
    String project = config.getDockerProjectName() != null ? config.getDockerProjectName()
        : "habench-db";
    return project + "_db-net";
  }
}
