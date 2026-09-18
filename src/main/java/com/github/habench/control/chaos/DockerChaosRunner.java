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
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.control.experiment.ChaosConfig;

public final class DockerChaosRunner {
  private static final Logger log = LogManager.getLogger(DockerChaosRunner.class);

  public ChaosInjectionResult inject(ChaosConfig config, long injectTs) throws Exception {
    String scenario = config.getScenario() != null ? config.getScenario().trim().toLowerCase()
        : "docker-stop-container";
    String container = DockerScenarioCatalog.resolveTargetContainer(config);
    List<String> cmd = buildInjectCommand(scenario, container, config);
    DockerExec.Result result = DockerExec.run(cmd, 120L);
    boolean ok = result.isSuccess();
    String message = ok ? "docker inject ok" : ("docker inject failed: " + result.getStderr());
    log.info("DockerChaosRunner {} on {} -> {}", scenario, container, message);
    return new ChaosInjectionResult(injectTs, container, scenario, String.join(" ", cmd), ok, message);
  }

  public void recover(ChaosConfig config, ChaosInjectionResult injection) throws Exception {
    if (config == null || injection == null || !config.isAutoRecoverContainer()) {
      return;
    }
    String container = injection.getUid() != null ? injection.getUid()
        : DockerScenarioCatalog.resolveTargetContainer(config);
    String scenario = injection.getScenario() != null ? injection.getScenario().toLowerCase() : "";
    List<String> cmd = buildRecoverCommand(scenario, container, config);
    DockerExec.Result result = DockerExec.run(cmd, 120L);
    if (!result.isSuccess()) {
      log.warn("DockerChaosRunner recover {}: {}", container, result.getStderr());
    } else {
      log.info("DockerChaosRunner recovered container {}", container);
    }
  }

  private List<String> buildInjectCommand(String scenario, String container, ChaosConfig config) {
    List<String> cmd = DockerExec.dockerCommand();
    switch (scenario) {
      case "docker-kill-container":
        cmd.add("kill");
        cmd.add(container);
        break;
      case "docker-pause-container":
        cmd.add("pause");
        cmd.add(container);
        break;
      case "docker-network-disconnect":
        cmd.add("network");
        cmd.add("disconnect");
        cmd.add("-f");
        cmd.add(DockerScenarioCatalog.resolveNetworkName(config));
        cmd.add(container);
        break;
      case "docker-stop-container":
      default:
        cmd.add("stop");
        cmd.add("-t");
        cmd.add("5");
        cmd.add(container);
        break;
    }
    return cmd;
  }

  private List<String> buildRecoverCommand(String scenario, String container, ChaosConfig config) {
    List<String> cmd = new ArrayList<String>();
    switch (scenario) {
      case "docker-pause-container":
        cmd = DockerExec.dockerCommand();
        cmd.add("unpause");
        cmd.add(container);
        break;
      case "docker-network-disconnect":
        cmd = DockerExec.dockerCommand();
        cmd.add("network");
        cmd.add("connect");
        cmd.add(DockerScenarioCatalog.resolveNetworkName(config));
        cmd.add(container);
        break;
      case "docker-kill-container":
      case "docker-stop-container":
      default:
        cmd = DockerExec.dockerCommand();
        cmd.add("start");
        cmd.add(container);
        break;
    }
    return cmd;
  }
}
