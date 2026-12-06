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

package com.github.habench.control.experiment;

/**
 * Post-experiment Markdown/HTML report generation (via
 * {@code generate_ha_report.py}).
 *
 * <pre>
 * experiment:
 *   report:
 *     enabled: true          # default: generate after COMPLETED
 *     collectHw: true        # SSH collect CPU/mem/disk + DB version (default on)
 *     collectHostMetrics: true   # upload sampler script; fetch after run (default on)
 *     hostSampleIntervalSec: 10
 *     logicalDataBytes: 0    # optional; compression_ratio = logical / dir_after
 *     dataPaths: []          # override db-capabilities data_paths_hint
 *     onFailed: false        # also generate when phase is FAILED
 *     failOnError: false     # when true, report script failure fails the experiment
 *     uiUrl: ""              # default HABENCH_UI_URL or http://127.0.0.1:8080
 *     outDir: ""             # default &lt;repo&gt;/generated/reports/&lt;experimentId&gt;
 *     script: ""             # path to generate_ha_report.py (auto-resolve if empty)
 *     python: python3
 *     timeoutSec: 300
 *     benchmarkLog: ""       # default: ./benchmark.log (cwd = target/run)
 * </pre>
 *
 * Global overrides (optional):
 * <ul>
 *   <li>{@code -Dhabench.report.enabled=false} / {@code HABENCH_REPORT_ENABLED=0}</li>
 *   <li>{@code -Dhabench.report.collectHw=true} / {@code HABENCH_REPORT_COLLECT_HW=1}</li>
 *   <li>{@code -Dhabench.report.collectHostMetrics=true} /
 *       {@code HABENCH_REPORT_COLLECT_HOST_METRICS=1}</li>
 *   <li>{@code -Dhabench.report.failOnError=true} / {@code HABENCH_REPORT_FAIL_ON_ERROR=1}</li>
 * </ul>
 */
public class ReportConfig {
  /** When true (default), generate HTML/MD report after a successful COMPLETED run. */
  private boolean enabled = true;
  /** SSH to JDBC/blade hosts for hardware + version (needs passwordless SSH). */
  private boolean collectHw = true;
  /**
   * Upload {@code host_metrics_collector.sh}, sample locally on nodes during the run,
   * fetch CSV + data-dir sizes after COMPLETED/FAILED (no SSH polling mid-run).
   */
  private boolean collectHostMetrics = true;
  /** Remote sampler interval seconds (default 10). */
  private int hostSampleIntervalSec = 10;
  /**
   * Optional logical data size in bytes for compression ratio
   * ({@code logical / cluster_bytes_after}). 0 = omit ratio.
   */
  private long logicalDataBytes = 0L;
  /** Override {@code disk_compression.data_paths_hint} from db-capabilities. */
  private java.util.List<String> dataPaths = new java.util.ArrayList<String>();
  /** Also generate when the experiment ends in FAILED. */
  private boolean onFailed = false;
  /**
   * When true, a failed {@code generate_ha_report.py} run fails the experiment instead of
   * soft-skipping. Formal matrix sets {@code HABENCH_REPORT_FAIL_ON_ERROR=1}.
   */
  private boolean failOnError = false;
  /** Console base URL for live TPS/SQL charts; empty = env / default localhost. */
  private String uiUrl = "";
  /** Output directory; empty = {@code <repo>/generated/reports/<experimentId>}. */
  private String outDir = "";
  /** Explicit path to {@code generate_ha_report.py}; empty = auto-discover. */
  private String script = "";
  private String python = "python3";
  private int timeoutSec = 300;
  /** Path to {@code benchmark.log}; empty = {@code ./benchmark.log} if present. */
  private String benchmarkLog = "";
  private boolean noChart = false;
  private boolean noHtml = false;
  /** Remote kwbase home for version probe when {@code collectHw} is true. */
  private String kwbaseHome = "/data/fyx/kaiwudb";

  public boolean isEnabled() {
    return enabled;
  }

  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  public boolean isCollectHw() {
    return collectHw;
  }

  public void setCollectHw(boolean collectHw) {
    this.collectHw = collectHw;
  }

  public boolean isCollectHostMetrics() {
    return collectHostMetrics;
  }

  public void setCollectHostMetrics(boolean collectHostMetrics) {
    this.collectHostMetrics = collectHostMetrics;
  }

  public int getHostSampleIntervalSec() {
    return hostSampleIntervalSec;
  }

  public void setHostSampleIntervalSec(int hostSampleIntervalSec) {
    this.hostSampleIntervalSec = hostSampleIntervalSec;
  }

  public long getLogicalDataBytes() {
    return logicalDataBytes;
  }

  public void setLogicalDataBytes(long logicalDataBytes) {
    this.logicalDataBytes = logicalDataBytes;
  }

  public java.util.List<String> getDataPaths() {
    return dataPaths;
  }

  public void setDataPaths(java.util.List<String> dataPaths) {
    this.dataPaths = dataPaths != null ? dataPaths : new java.util.ArrayList<String>();
  }

  public boolean isOnFailed() {
    return onFailed;
  }

  public void setOnFailed(boolean onFailed) {
    this.onFailed = onFailed;
  }

  public boolean isFailOnError() {
    return failOnError;
  }

  public void setFailOnError(boolean failOnError) {
    this.failOnError = failOnError;
  }

  public String getUiUrl() {
    return uiUrl;
  }

  public void setUiUrl(String uiUrl) {
    this.uiUrl = uiUrl;
  }

  public String getOutDir() {
    return outDir;
  }

  public void setOutDir(String outDir) {
    this.outDir = outDir;
  }

  public String getScript() {
    return script;
  }

  public void setScript(String script) {
    this.script = script;
  }

  public String getPython() {
    return python;
  }

  public void setPython(String python) {
    this.python = python;
  }

  public int getTimeoutSec() {
    return timeoutSec;
  }

  public void setTimeoutSec(int timeoutSec) {
    this.timeoutSec = timeoutSec;
  }

  public String getBenchmarkLog() {
    return benchmarkLog;
  }

  public void setBenchmarkLog(String benchmarkLog) {
    this.benchmarkLog = benchmarkLog;
  }

  public boolean isNoChart() {
    return noChart;
  }

  public void setNoChart(boolean noChart) {
    this.noChart = noChart;
  }

  public boolean isNoHtml() {
    return noHtml;
  }

  public void setNoHtml(boolean noHtml) {
    this.noHtml = noHtml;
  }

  public String getKwbaseHome() {
    return kwbaseHome;
  }

  public void setKwbaseHome(String kwbaseHome) {
    this.kwbaseHome = kwbaseHome;
  }

  /**
   * Effective enabled flag after system property / env overrides.
   * Property {@code habench.report.enabled} and env {@code HABENCH_REPORT_ENABLED}
   * win over YAML when set.
   */
  public boolean isEffectivelyEnabled() {
    String prop = System.getProperty("habench.report.enabled");
    if (prop != null && !prop.trim().isEmpty()) {
      return parseBool(prop, enabled);
    }
    String env = System.getenv("HABENCH_REPORT_ENABLED");
    if (env != null && !env.trim().isEmpty()) {
      return parseBool(env, enabled);
    }
    return enabled;
  }

  public boolean isEffectivelyCollectHw() {
    String prop = System.getProperty("habench.report.collectHw");
    if (prop != null && !prop.trim().isEmpty()) {
      return parseBool(prop, collectHw);
    }
    String env = System.getenv("HABENCH_REPORT_COLLECT_HW");
    if (env != null && !env.trim().isEmpty()) {
      return parseBool(env, collectHw);
    }
    return collectHw;
  }

  public boolean isEffectivelyCollectHostMetrics() {
    String prop = System.getProperty("habench.report.collectHostMetrics");
    if (prop != null && !prop.trim().isEmpty()) {
      return parseBool(prop, collectHostMetrics);
    }
    String env = System.getenv("HABENCH_REPORT_COLLECT_HOST_METRICS");
    if (env != null && !env.trim().isEmpty()) {
      return parseBool(env, collectHostMetrics);
    }
    return collectHostMetrics;
  }

  public boolean isEffectivelyFailOnError() {
    String prop = System.getProperty("habench.report.failOnError");
    if (prop != null && !prop.trim().isEmpty()) {
      return parseBool(prop, failOnError);
    }
    String env = System.getenv("HABENCH_REPORT_FAIL_ON_ERROR");
    if (env != null && !env.trim().isEmpty()) {
      return parseBool(env, failOnError);
    }
    return failOnError;
  }

  private static boolean parseBool(String raw, boolean fallback) {
    String v = raw.trim().toLowerCase();
    if ("1".equals(v) || "true".equals(v) || "yes".equals(v) || "on".equals(v)) {
      return true;
    }
    if ("0".equals(v) || "false".equals(v) || "no".equals(v) || "off".equals(v)) {
      return false;
    }
    return fallback;
  }
}
