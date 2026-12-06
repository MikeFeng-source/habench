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

package com.github.habench.report;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.control.experiment.ExperimentPhase;
import com.github.habench.control.experiment.ReportConfig;
import com.github.habench.control.orchestrator.ExperimentRun;
import com.github.habench.ui.ExperimentStatePublisher;
import com.github.habench.ui.ingest.UiIngestClient;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

/**
 * Invokes {@code generate_ha_report.py} after an experiment finishes.
 * Soft-fail by default; set {@code report.failOnError} /
 * {@code HABENCH_REPORT_FAIL_ON_ERROR=1} to fail the experiment on report errors.
 */
public final class ExperimentMarkdownReportGenerator {
  private static final Logger log = LogManager.getLogger(ExperimentMarkdownReportGenerator.class);
  private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
  private static final String SCRIPT_REL_CURSOR =
      ".cursor/skills/habench-ha-report/scripts/generate_ha_report.py";
  private static final String SCRIPT_REL_SCRIPTS = "scripts/ha-report/generate_ha_report.py";

  private ExperimentMarkdownReportGenerator() {}

  /**
   * Resolve the directory where report artifacts (including host_metrics/) are written.
   */
  public static File resolveReportOutDir(ExperimentRun run) {
    if (run == null || run.getConfig() == null) {
      return new File("generated/reports/unknown");
    }
    ReportConfig cfg = run.getConfig().getReport();
    if (cfg == null) {
      cfg = new ReportConfig();
    }
    File script = resolveScript(cfg);
    File repoRoot = script != null ? findRepoRoot(script.getParentFile()) : findRepoRoot(new File("."));
    return resolveOutDir(run, cfg, repoRoot);
  }

  /**
   * Generate Markdown/HTML report when {@link ReportConfig} says so.
   *
   * @param leanReportJson optional lean {@code report.json} from {@link ExperimentReportWriter}
   * @return HTML report file if generated successfully
   */
  public static Optional<File> maybeGenerate(ExperimentRun run, File leanReportJson) {
    if (run == null || run.getConfig() == null) {
      return Optional.empty();
    }
    ReportConfig cfg = run.getConfig().getReport();
    if (cfg == null) {
      cfg = new ReportConfig();
    }
    if (!cfg.isEffectivelyEnabled()) {
      log.info("Auto report skipped (report.enabled=false) for {}", run.getExperimentId());
      return Optional.empty();
    }
    ExperimentPhase phase = run.getPhase();
    if (phase == ExperimentPhase.FAILED && !cfg.isOnFailed()) {
      log.info("Auto report skipped for FAILED experiment {} (report.onFailed=false)",
          run.getExperimentId());
      return Optional.empty();
    }
    if (phase != ExperimentPhase.COMPLETED && phase != ExperimentPhase.FAILED) {
      return Optional.empty();
    }

    try {
      return Optional.ofNullable(generate(run, leanReportJson, cfg));
    } catch (Exception e) {
      if (cfg.isEffectivelyFailOnError()) {
        throw new IllegalStateException(
            "report generation failed for " + run.getExperimentId() + ": " + e.getMessage(), e);
      }
      log.warn("Auto report generation failed for {}: {}", run.getExperimentId(), e.getMessage());
      log.debug("Auto report failure detail", e);
      return Optional.empty();
    }
  }

  private static File generate(ExperimentRun run, File leanReportJson, ReportConfig cfg)
      throws Exception {
    File script = resolveScript(cfg);
    if (script == null || !script.isFile()) {
      throw new IllegalStateException(
          "generate_ha_report.py not found (set experiment.report.script or keep repo skill tree)");
    }

    File repoRoot = findRepoRoot(script.getParentFile());
    File outDir = resolveOutDir(run, cfg, repoRoot);
    if (!outDir.exists() && !outDir.mkdirs()) {
      throw new IllegalStateException("cannot create report outDir " + outDir.getAbsolutePath());
    }

    File richJson = new File(outDir, "current.json");
    Map<String, Object> snap = ExperimentStatePublisher.snapshot(run);
    Files.writeString(richJson.toPath(), GSON.toJson(snap) + "\n", StandardCharsets.UTF_8);

    String yamlPath = run.getConfig().getSourceYamlPath();
    bundleExperimentYaml(outDir, yamlPath);

    File mdOut = new File(outDir, "report.md");
    List<String> cmd = new ArrayList<String>();
    String python = cfg.getPython() != null && !cfg.getPython().trim().isEmpty()
        ? cfg.getPython().trim()
        : "python3";
    cmd.add(python);
    cmd.add(script.getAbsolutePath());

    String uiUrl = resolveUiUrl(cfg);
    boolean useUi = uiUrl != null && !uiUrl.isEmpty() && uiLooksAlive(uiUrl, run.getExperimentId());
    if (useUi) {
      cmd.add("--ui-url");
      cmd.add(uiUrl.contains("#") ? uiUrl : uiUrl + "/#/experiment");
    } else {
      cmd.add("--from-json");
      cmd.add(richJson.getAbsolutePath());
    }

    if (yamlPath != null && !yamlPath.trim().isEmpty() && new File(yamlPath).isFile()) {
      cmd.add("--experiment-yaml");
      cmd.add(new File(yamlPath).getAbsolutePath());
    }

    File benchLog = resolveBenchmarkLog(cfg);
    if (benchLog != null) {
      cmd.add("--benchmark-log");
      cmd.add(benchLog.getAbsolutePath());
    }

    if (cfg.isEffectivelyCollectHw()) {
      cmd.add("--collect-hw");
      if (cfg.getKwbaseHome() != null && !cfg.getKwbaseHome().trim().isEmpty()) {
        cmd.add("--kwbase-home");
        cmd.add(cfg.getKwbaseHome().trim());
      }
    }
    if (cfg.isNoChart()) {
      cmd.add("--no-chart");
    }
    if (cfg.isNoHtml()) {
      cmd.add("--no-html");
    }

    cmd.add("-o");
    cmd.add(mdOut.getAbsolutePath());

    log.info("Generating experiment report: {}", String.join(" ", cmd));
    ProcessBuilder pb = new ProcessBuilder(cmd);
    pb.redirectErrorStream(true);
    if (repoRoot != null) {
      pb.directory(repoRoot);
    }
    Map<String, String> procEnv = pb.environment();
    String sshPortEnv = System.getenv("HAB_SSH_PORT");
    if (sshPortEnv != null && !sshPortEnv.trim().isEmpty()) {
      procEnv.put("HAB_SSH_PORT", sshPortEnv.trim());
    } else {
      procEnv.putIfAbsent("HAB_SSH_PORT", "2233");
    }
    Process proc;
    try {
      proc = pb.start();
    } catch (Exception spawnEx) {
      // Java 21+/25 on some hosts: "Failed to exec spawn helper" for direct python3.
      // Fall back to bash -c with absolute interpreter.
      log.warn("Direct report ProcessBuilder failed ({}), retrying via /bin/bash -c",
          spawnEx.getMessage());
      StringBuilder shell = new StringBuilder();
      for (int i = 0; i < cmd.size(); i++) {
        if (i > 0) {
          shell.append(' ');
        }
        shell.append(shellQuote(cmd.get(i)));
      }
      ProcessBuilder viaBash = new ProcessBuilder("/bin/bash", "-c", shell.toString());
      viaBash.redirectErrorStream(true);
      if (repoRoot != null) {
        viaBash.directory(repoRoot);
      }
      viaBash.environment().putAll(procEnv);
      try {
        proc = viaBash.start();
      } catch (Exception bashEx) {
        if (useUi && richJson.isFile()) {
          log.warn("bash spawn also failed ({}); forcing --from-json via bash", bashEx.getMessage());
          List<String> offline = new ArrayList<String>();
          offline.add(python);
          offline.add(script.getAbsolutePath());
          offline.add("--from-json");
          offline.add(richJson.getAbsolutePath());
          if (yamlPath != null && !yamlPath.trim().isEmpty() && new File(yamlPath).isFile()) {
            offline.add("--experiment-yaml");
            offline.add(new File(yamlPath).getAbsolutePath());
          }
          if (benchLog != null) {
            offline.add("--benchmark-log");
            offline.add(benchLog.getAbsolutePath());
          }
          if (cfg.isNoChart()) {
            offline.add("--no-chart");
          }
          if (cfg.isNoHtml()) {
            offline.add("--no-html");
          }
          offline.add("-o");
          offline.add(mdOut.getAbsolutePath());
          StringBuilder sh2 = new StringBuilder();
          for (int i = 0; i < offline.size(); i++) {
            if (i > 0) {
              sh2.append(' ');
            }
            sh2.append(shellQuote(offline.get(i)));
          }
          ProcessBuilder viaBash2 = new ProcessBuilder("/bin/bash", "-c", sh2.toString());
          viaBash2.redirectErrorStream(true);
          if (repoRoot != null) {
            viaBash2.directory(repoRoot);
          }
          viaBash2.environment().putAll(procEnv);
          proc = viaBash2.start();
        } else {
          throw bashEx;
        }
      }
    }
    StringBuilder output = new StringBuilder();
    try (BufferedReader reader = new BufferedReader(
        new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
      String line;
      while ((line = reader.readLine()) != null) {
        output.append(line).append('\n');
        if (line.length() < 400) {
          log.info("[report] {}", line);
        }
      }
    }
    int timeout = Math.max(30, cfg.getTimeoutSec());
    boolean finished = proc.waitFor(timeout, TimeUnit.SECONDS);
    if (!finished) {
      proc.destroyForcibly();
      throw new IllegalStateException("report script timed out after " + timeout + "s");
    }
    int code = proc.exitValue();
    if (code != 0) {
      throw new IllegalStateException(
          "report script exit " + code + ": " + trimTail(output.toString(), 800));
    }

    File html = new File(outDir, "report.html");
    File primary = html.isFile() ? html : mdOut;
    log.info("Experiment report written: {}", primary.getAbsolutePath());
    return primary;
  }

  private static String resolveUiUrl(ReportConfig cfg) {
    if (cfg.getUiUrl() != null && !cfg.getUiUrl().trim().isEmpty()) {
      return trimSlash(cfg.getUiUrl().trim());
    }
    String env = System.getenv(UiIngestClient.ENV_UI_URL);
    if (env != null && !env.trim().isEmpty()) {
      return trimSlash(env.trim());
    }
    return "http://127.0.0.1:8080";
  }

  private static boolean uiLooksAlive(String uiUrl, String experimentId) {
    try {
      java.net.http.HttpClient http = java.net.http.HttpClient.newBuilder()
          .connectTimeout(java.time.Duration.ofSeconds(2))
          .build();
      String base = trimSlash(uiUrl.replaceAll("#.*$", ""));
      java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder()
          .uri(java.net.URI.create(base + "/api/experiments/current"))
          .timeout(java.time.Duration.ofSeconds(3))
          .GET()
          .build();
      java.net.http.HttpResponse<String> resp =
          http.send(req, java.net.http.HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      if (resp.statusCode() / 100 != 2) {
        return false;
      }
      String body = resp.body();
      return body != null && body.contains("\"experiment_id\"")
          && (experimentId == null || experimentId.isEmpty() || body.contains(experimentId));
    } catch (Exception e) {
      log.debug("UI probe failed for {}: {}", uiUrl, e.getMessage());
      return false;
    }
  }

  private static File resolveOutDir(ExperimentRun run, ReportConfig cfg, File repoRoot) {
    if (cfg.getOutDir() != null && !cfg.getOutDir().trim().isEmpty()) {
      return new File(cfg.getOutDir().trim());
    }
    File base = repoRoot != null ? repoRoot : new File(".").getAbsoluteFile();
    return new File(new File(base, "generated/reports"), run.getExperimentId());
  }

  /** Copy source YAML into the report dir as {@code experiment.yaml} for dbench packs. */
  private static void bundleExperimentYaml(File outDir, String yamlPath) {
    if (yamlPath == null || yamlPath.trim().isEmpty()) {
      return;
    }
    File src = new File(yamlPath.trim());
    if (!src.isFile()) {
      return;
    }
    File dest = new File(outDir, "experiment.yaml");
    try {
      if (src.getCanonicalFile().equals(dest.getCanonicalFile())) {
        return;
      }
      Files.copy(src.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
      log.info("Bundled experiment.yaml into {}", dest.getAbsolutePath());
    } catch (Exception e) {
      log.warn("Could not bundle experiment.yaml: {}", e.getMessage());
    }
  }

  private static File resolveBenchmarkLog(ReportConfig cfg) {
    if (cfg.getBenchmarkLog() != null && !cfg.getBenchmarkLog().trim().isEmpty()) {
      File f = new File(cfg.getBenchmarkLog().trim());
      return f.isFile() ? f : null;
    }
    File cwd = new File("benchmark.log");
    if (cwd.isFile()) {
      return cwd.getAbsoluteFile();
    }
    File underRun = new File("target/run/benchmark.log");
    if (underRun.isFile()) {
      return underRun.getAbsoluteFile();
    }
    return null;
  }

  private static File resolveScript(ReportConfig cfg) {
    if (cfg.getScript() != null && !cfg.getScript().trim().isEmpty()) {
      File f = new File(cfg.getScript().trim());
      if (f.isFile()) {
        return f.getAbsoluteFile();
      }
    }
    String prop = System.getProperty("habench.report.script");
    if (prop != null && !prop.trim().isEmpty()) {
      File f = new File(prop.trim());
      if (f.isFile()) {
        return f.getAbsoluteFile();
      }
    }
    File fromCwd = walkForScript(new File(".").getAbsoluteFile());
    if (fromCwd != null) {
      return fromCwd;
    }
    String home = System.getenv("HABENCH_HOME");
    if (home != null && !home.trim().isEmpty()) {
      for (String rel : new String[] {SCRIPT_REL_SCRIPTS, SCRIPT_REL_CURSOR}) {
        File f = new File(home.trim(), rel);
        if (f.isFile()) {
          return f.getAbsoluteFile();
        }
      }
    }
    return null;
  }

  private static File walkForScript(File start) {
    File dir = start;
    for (int i = 0; i < 8 && dir != null; i++) {
      for (String rel : new String[] {SCRIPT_REL_SCRIPTS, SCRIPT_REL_CURSOR}) {
        File candidate = new File(dir, rel);
        if (candidate.isFile()) {
          return candidate.getAbsoluteFile();
        }
        candidate = new File(dir, "../" + rel);
        if (candidate.isFile()) {
          return candidate.getAbsoluteFile();
        }
      }
      dir = dir.getParentFile();
    }
    return null;
  }

  private static File findRepoRoot(File from) {
    File dir = from;
    for (int i = 0; i < 10 && dir != null; i++) {
      if (new File(dir, "pom.xml").isFile() || new File(dir, "generated/reports").isDirectory()) {
        return dir;
      }
      dir = dir.getParentFile();
    }
    return null;
  }

  private static String trimSlash(String url) {
    String u = url.trim();
    while (u.endsWith("/")) {
      u = u.substring(0, u.length() - 1);
    }
    return u;
  }

  private static String trimTail(String s, int max) {
    if (s == null) {
      return "";
    }
    String t = s.trim();
    return t.length() <= max ? t : t.substring(t.length() - max);
  }

  private static String shellQuote(String arg) {
    if (arg == null) {
      return "''";
    }
    return "'" + arg.replace("'", "'\\''") + "'";
  }
}
