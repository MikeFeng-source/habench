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

package com.github.habench;

import java.util.Map;

import com.github.habench.control.ExperimentRunner;
import com.github.habench.ui.UIServer;
import com.github.habench.ui.UIServerHolder;
import com.github.habench.ui.UiServerConfig;
import com.github.habench.util.BuildInfo;
import com.github.habench.util.ClasspathVerifier;

/**
 * habench entry point.
 * <ul>
 *   <li>{@code java ... Habench --serve [--port 8080] [--bind 127.0.0.1] [--token SECRET]}</li>
 *   <li>{@code java ... Habench --experiment profiles/exp.yaml}</li>
 * </ul>
 */
public final class Habench {
  private Habench() {}

  public static void main(String[] args) throws Exception {
    if (args.length > 0 && "--serve".equals(args[0])) {
      runServe(args);
      return;
    }

    String experiment = null;
    for (int i = 0; i < args.length; i++) {
      if ("--experiment".equals(args[i]) && i + 1 < args.length) {
        experiment = args[i + 1];
        break;
      }
      if (args[i].endsWith(".yaml") || args[i].endsWith(".yml")) {
        experiment = args[i];
        break;
      }
    }
    if (experiment == null) {
      printUsage();
      System.exit(2);
    }
    new ExperimentRunner().run(experiment);
  }

  private static void runServe(String[] args) throws Exception {
    ClasspathVerifier.verifyHaClasses();
    UiServerConfig config = UiServerConfig.fromArgsAndEnv(args);
    UIServer uiServer = new UIServer(config);
    UIServerHolder.register(uiServer);
    uiServer.start();
    int listenPort = uiServer.getPort();
    Map<String, Object> build = BuildInfo.snapshot();
    System.out.println();
    System.out.println("========================================");
    System.out.println("  habench UI 已启动（前台运行）");
    System.out.println("  请勿关闭此终端；按 Ctrl+C 停止服务");
    System.out.println("========================================");
    System.out.println("  版本: " + build.get("implementation_version"));
    System.out.println("  代码源: " + build.get("code_source"));
    System.out.println("  监听: " + config.getBindHost() + ":" + listenPort);
    System.out.println("  写接口鉴权: " + (config.writeApisRequireToken() ? "需要 token" : "本机免密"));
    System.out.println("  浏览器打开:");
    System.out.println("    http://127.0.0.1:" + listenPort + "/#/experiment/config");
    if (!config.isLoopbackBind()) {
      System.out.println("    http://<this-host>:" + listenPort + "/#/experiment/config");
      System.out.println("  远程写接口请带: Authorization: Bearer <token>");
      System.out.println("  浏览器可在 localStorage 设置 habench.ui.token");
    }
    System.out.println();
    System.out.println("  实时指标: 先起本 UI，再另开终端 ./runExperiment.sh <yaml>");
    System.out.println("  实验在独立 JVM 运行，经 /api/metrics/ingest 推送到本进程");
    System.out.println("  （可选 HABENCH_EXPERIMENT_IN_UI=1 仍可塞进 UI 同进程）");
    System.out.println();
    System.out.println("  注意: mvn package 之后必须重启本进程");
    System.out.println("========================================");
    System.out.println();
    uiServer.join();
  }

  private static void printUsage() {
    System.err.println("Usage:");
    System.err.println("  Habench --serve [--port 8080] [--bind 127.0.0.1] [--token SECRET]");
    System.err.println("              [--metrics-store <path.json>]");
    System.err.println("  Habench --experiment <path-to-experiment.yaml>");
    System.err.println();
    System.err.println("Env: HABENCH_BIND, HABENCH_UI_TOKEN, HABENCH_EXPERIMENT_ROOT");
    System.err.println("Non-loopback --bind requires --token (or HABENCH_UI_TOKEN).");
  }
}
