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

package com.github.habench.metric;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.control.capability.DbCapability;
import com.github.habench.control.capability.DbCapabilityRegistry;
import com.github.habench.control.chaos.ChaosBladeEndpoint;
import com.github.habench.control.chaos.ChaosSshExecutor;
import com.github.habench.lab.LabHostUtil;
import com.github.habench.control.experiment.ChaosBladeTarget;
import com.github.habench.control.experiment.ChaosConfig;
import com.github.habench.control.experiment.ConnectionEndpoint;
import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.control.experiment.ReportConfig;
import com.github.habench.control.orchestrator.ExperimentRun;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Uploads {@code host_metrics_collector.sh} to DB nodes, starts local sampling
 * (no SSH during the run), then stops and fetches CSV/JSON for the report.
 */
public final class HostMetricsRemoteCollector {
  private static final Logger log = LogManager.getLogger(HostMetricsRemoteCollector.class);
  private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
  private static final String SCRIPT_REL = "scripts/ha-node/host_metrics_collector.sh";
  private static final String REMOTE_BASE = "/data/fyx/habench";
  private static final String REMOTE_SCRIPT = REMOTE_BASE + "/host_metrics_collector.sh";

  private final ExperimentRun run;
  private final List<ChaosBladeEndpoint> endpoints;
  private final List<String> dataPaths;
  private final List<String> algorithms;
  private final int intervalSec;
  private final long logicalBytes;
  private final File localScript;
  private boolean started;
  private boolean fetched;
  private File localOutDir;

  private HostMetricsRemoteCollector(
      ExperimentRun run,
      List<ChaosBladeEndpoint> endpoints,
      List<String> dataPaths,
      List<String> algorithms,
      int intervalSec,
      long logicalBytes,
      File localScript) {
    this.run = run;
    this.endpoints = endpoints;
    this.dataPaths = dataPaths;
    this.algorithms = algorithms;
    this.intervalSec = intervalSec;
    this.logicalBytes = logicalBytes;
    this.localScript = localScript;
  }

  /** Returns null when disabled or misconfigured (caller treats as no-op). */
  public static HostMetricsRemoteCollector maybeCreate(ExperimentRun run) {
    if (run == null || run.getConfig() == null) {
      return null;
    }
    ReportConfig report = run.getConfig().getReport();
    if (report == null || !report.isEffectivelyCollectHostMetrics()) {
      return null;
    }
    File script = resolveLocalScript();
    if (script == null || !script.isFile()) {
      log.warn("collectHostMetrics enabled but {} not found; skipping", SCRIPT_REL);
      return null;
    }
    List<ChaosBladeEndpoint> endpoints = resolveEndpoints(run.getConfig());
    if (endpoints.isEmpty()) {
      log.warn("collectHostMetrics enabled but no SSH hosts (bladeTargets / JDBC); skipping");
      return null;
    }
    List<String> paths = resolveDataPaths(run.getConfig(), report);
    List<String> algos = resolveAlgorithms(run.getConfig());
    int interval = Math.max(1, report.getHostSampleIntervalSec());
    long logical = report.getLogicalDataBytes();
    return new HostMetricsRemoteCollector(
        run, endpoints, paths, algos, interval, logical, script);
  }

  public void startQuietly() {
    if (started) {
      return;
    }
    try {
      start();
      started = true;
      run.addEvent(run.getPhase(),
          "host metrics collector started on " + endpoints.size() + " node(s)");
    } catch (Exception e) {
      log.warn("Failed to start host metrics collector: {}", e.getMessage());
      log.debug("host metrics start detail", e);
    }
  }

  /**
   * Stop remote collectors, fetch artifacts into {@code reportOutDir}/host_metrics,
   * write {@code datadir_size.json}. Safe to call multiple times.
   */
  public void stopAndFetchQuietly(File reportOutDir) {
    if (fetched) {
      return;
    }
    this.localOutDir = reportOutDir != null
        ? new File(reportOutDir, "host_metrics")
        : new File("generated/reports/" + run.getExperimentId() + "/host_metrics");
    try {
      stopAndFetch();
      fetched = true;
    } catch (Exception e) {
      log.warn("Failed to stop/fetch host metrics: {}", e.getMessage());
      log.debug("host metrics fetch detail", e);
    }
  }

  private void start() throws Exception {
    String pathsCsv = String.join(",", dataPaths);
    String expId = run.getExperimentId();
    for (ChaosBladeEndpoint ep : endpoints) {
      if (ep.getTargetHost() == null || ep.getTargetHost().isEmpty()) {
        continue;
      }
      String remoteOut = remoteOutDir(expId, ep.getTargetHost());
      runSsh(ep, "mkdir -p " + shellQuote(REMOTE_BASE));
      scpTo(ep, localScript, REMOTE_SCRIPT);
      String cgroupDb = inferCgroupDb(run.getConfig());
      String startCmd = "chmod +x " + shellQuote(REMOTE_SCRIPT)
          + " && mkdir -p " + shellQuote(remoteOut)
          + " && " + shellQuote(REMOTE_SCRIPT)
          + " start --out " + shellQuote(remoteOut)
          + " --interval " + intervalSec
          + (pathsCsv.isEmpty() ? "" : " --paths " + shellQuote(pathsCsv))
          + (cgroupDb.isEmpty() ? "" : " --cgroup-db " + shellQuote(cgroupDb))
          + " --experiment-id " + shellQuote(expId);
      ChaosSshExecutor.Captured cap = runSsh(ep, startCmd);
      if (cap.exitCode != 0) {
        log.warn("host metrics start on {} exit={}: {}",
            ep.label(), cap.exitCode, trim(cap.output, 300));
      } else {
        log.info("host metrics start {}: {}", ep.label(), trim(cap.output, 200));
      }
    }
  }

  private void stopAndFetch() throws Exception {
    if (!localOutDir.exists() && !localOutDir.mkdirs()) {
      throw new IllegalStateException("cannot create " + localOutDir.getAbsolutePath());
    }
    String expId = run.getExperimentId();
    List<Map<String, Object>> nodes = new ArrayList<Map<String, Object>>();
    long clusterBefore = 0L;
    long clusterAfter = 0L;
    long clusterWrite = 0L;
    long clusterRead = 0L;

    for (ChaosBladeEndpoint ep : endpoints) {
      if (ep.getTargetHost() == null || ep.getTargetHost().isEmpty()) {
        continue;
      }
      String host = ep.getTargetHost();
      String remoteOut = remoteOutDir(expId, host);
      ChaosSshExecutor.Captured stop = runSsh(ep,
          shellQuote(REMOTE_SCRIPT) + " stop --out " + shellQuote(remoteOut));
      if (stop.exitCode != 0) {
        log.warn("host metrics stop on {} exit={}: {}",
            ep.label(), stop.exitCode, trim(stop.output, 300));
      }

      File hostDir = new File(localOutDir, sanitizeHost(host));
      if (!hostDir.exists() && !hostDir.mkdirs()) {
        throw new IllegalStateException("cannot create " + hostDir.getAbsolutePath());
      }
      // Do not use remote "dir/." — OpenSSH scp rejects it ("unexpected filename: .").
      fetchRemoteDir(ep, remoteOut, hostDir);

      File summary = new File(hostDir, "summary.json");
      File metricsCsv = new File(hostDir, "metrics.csv");
      Map<String, Object> node = new LinkedHashMap<String, Object>();
      node.put("host", host);
      long before = 0L;
      long after = 0L;
      long writeBytes = 0L;
      long readBytes = 0L;
      if (summary.isFile()) {
        try {
          String text = Files.readString(summary.toPath(), StandardCharsets.UTF_8);
          JsonObject obj = JsonParser.parseString(text).getAsJsonObject();
          before = pathTotal(obj.get("bytes_before"));
          after = pathTotal(obj.get("bytes_after"));
          if (obj.has("disk_device") && !obj.get("disk_device").isJsonNull()) {
            node.put("disk_device", obj.get("disk_device").getAsString());
          }
          if (obj.has("data_paths")) {
            node.put("data_paths", GSON.fromJson(obj.get("data_paths"), List.class));
          }
          if (obj.has("disk_write_bytes_total") && obj.get("disk_write_bytes_total").isJsonPrimitive()) {
            writeBytes = obj.get("disk_write_bytes_total").getAsLong();
          }
          if (obj.has("disk_read_bytes_total") && obj.get("disk_read_bytes_total").isJsonPrimitive()) {
            readBytes = obj.get("disk_read_bytes_total").getAsLong();
          }
        } catch (Exception e) {
          log.warn("parse summary.json for {}: {}", host, e.getMessage());
        }
      }
      if (writeBytes <= 0L && metricsCsv.isFile()) {
        long[] io = integrateDiskBytesFromCsv(metricsCsv);
        readBytes = io[0];
        writeBytes = io[1];
      }
      long growth = after - before;
      node.put("bytes_before", before);
      node.put("bytes_after", after);
      node.put("growth_bytes", growth);
      node.put("disk_read_bytes_total", readBytes);
      node.put("disk_write_bytes_total", writeBytes);
      // 原始数据 = 压测窗口磁盘写入 IO；压缩比 = 原始数据 / (after - before)
      if (writeBytes > 0L && growth > 0L) {
        node.put("compression_ratio", (double) writeBytes / (double) growth);
      } else {
        node.put("compression_ratio", null);
      }
      node.put("metrics_csv", metricsCsv.isFile());
      nodes.add(node);
      clusterBefore += before;
      clusterAfter += after;
      clusterWrite += writeBytes;
      clusterRead += readBytes;
    }

    long growth = clusterAfter - clusterBefore;
    Map<String, Object> aggregate = new LinkedHashMap<String, Object>();
    aggregate.put("experiment_id", expId);
    aggregate.put("data_paths", dataPaths);
    aggregate.put("algorithms", algorithms);
    aggregate.put("nodes", nodes);
    aggregate.put("cluster_bytes_before", clusterBefore);
    aggregate.put("cluster_bytes_after", clusterAfter);
    aggregate.put("growth_bytes", growth);
    aggregate.put("disk_read_bytes_total", clusterRead);
    aggregate.put("disk_write_bytes_total", clusterWrite);
    // Prefer measured write IO; optional report.logicalDataBytes overrides as 原始数据.
    long original = logicalBytes > 0L ? logicalBytes : clusterWrite;
    aggregate.put("original_bytes", original > 0L ? original : null);
    if (original > 0L && growth > 0L) {
      aggregate.put("compression_ratio", (double) original / (double) growth);
    } else {
      aggregate.put("compression_ratio", null);
    }
    aggregate.put("note",
        "compression_ratio = original_bytes / (cluster_bytes_after - cluster_bytes_before); "
            + "original_bytes defaults to integrated disk_write_bytes_total (user write IO), "
            + "or report.logicalDataBytes when set. bytes_before is taken after prepare "
            + "(recreateSchema drop/load completed).");
    File parent = localOutDir.getParentFile();
    if (parent == null) {
      parent = localOutDir;
    }
    File outJson = new File(parent, "datadir_size.json");
    Files.writeString(outJson.toPath(), GSON.toJson(aggregate) + "\n", StandardCharsets.UTF_8);
    log.info("Host metrics fetched to {} (datadir_size={})",
        localOutDir.getAbsolutePath(), outJson.getAbsolutePath());
  }

  /**
   * Cgroup leaf id for host-metrics sampling. Prefers {@code experiment.databaseId},
   * then a token in the experiment name (postgresql, tidb, …).
   */
  static String inferCgroupDb(ExperimentConfig cfg) {
    if (cfg == null) {
      return "";
    }
    String id = cfg.getDatabaseId();
    if (id != null && !id.trim().isEmpty()) {
      return id.trim().toLowerCase();
    }
    String name = cfg.getName() == null ? "" : cfg.getName().toLowerCase();
    if (name.contains("postgresql")) {
      return "postgresql";
    }
    if (name.contains("influx")) {
      return "influxdb";
    }
    if (name.contains("mysql")) {
      return "mysql";
    }
    if (name.contains("tidb")) {
      return "tidb";
    }
    if (name.contains("kaiwudb")) {
      return "kaiwudb";
    }
    if (name.contains("oceanbase")) {
      return "oceanbase";
    }
    if (name.contains("cockroach")) {
      return "cockroachdb";
    }
    if (name.contains("yugabyte")) {
      return "yugabyte";
    }
    if (name.contains("tdengine")) {
      return "tdengine";
    }
    if (name.contains("iotdb")) {
      return "iotdb";
    }
    return "";
  }

  /** Integrate disk read/write bytes from metrics.csv; returns [read, write]. */
  static long[] integrateDiskBytesFromCsv(File csv) {
    long read = 0L;
    long write = 0L;
    if (csv == null || !csv.isFile()) {
      return new long[] {0L, 0L};
    }
    try {
      List<String> lines = Files.readAllLines(csv.toPath(), StandardCharsets.UTF_8);
      long prevTs = -1L;
      for (int i = 0; i < lines.size(); i++) {
        String line = lines.get(i).trim();
        if (line.isEmpty() || i == 0 && line.startsWith("epoch_ms")) {
          continue;
        }
        String[] p = line.split(",", -1);
        if (p.length < 6) {
          continue;
        }
        long ts;
        double rb;
        double wb;
        try {
          ts = (long) Double.parseDouble(p[0].trim());
          rb = Double.parseDouble(p[4].trim());
          wb = Double.parseDouble(p[5].trim());
        } catch (NumberFormatException e) {
          continue;
        }
        if (prevTs > 0L && ts > prevTs) {
          double dt = (ts - prevTs) / 1000.0;
          if (dt > 0) {
            read += Math.round(rb * dt);
            write += Math.round(wb * dt);
          }
        }
        prevTs = ts;
      }
    } catch (Exception e) {
      log.warn("integrate metrics.csv {}: {}", csv, e.getMessage());
    }
    return new long[] {read, write};
  }

  private static long pathTotal(JsonElement el) {
    if (el == null || el.isJsonNull()) {
      return 0L;
    }
    if (el.isJsonObject()) {
      JsonObject o = el.getAsJsonObject();
      if (o.has("_total") && o.get("_total").isJsonPrimitive()) {
        return o.get("_total").getAsLong();
      }
      long sum = 0L;
      for (Map.Entry<String, JsonElement> e : o.entrySet()) {
        if ("_total".equals(e.getKey())) {
          continue;
        }
        if (e.getValue() != null && e.getValue().isJsonPrimitive()) {
          sum += e.getValue().getAsLong();
        }
      }
      return sum;
    }
    if (el.isJsonPrimitive()) {
      return el.getAsLong();
    }
    return 0L;
  }

  private static String remoteOutDir(String expId, String host) {
    return REMOTE_BASE + "/host_metrics/" + sanitizeHost(expId) + "/" + sanitizeHost(host);
  }

  private static String sanitizeHost(String s) {
    if (s == null || s.isEmpty()) {
      return "unknown";
    }
    return s.replaceAll("[^A-Za-z0-9._-]", "_");
  }

  private static String shellQuote(String s) {
    if (s == null) {
      return "''";
    }
    return "'" + s.replace("'", "'\\''") + "'";
  }

  private static String trim(String s, int max) {
    if (s == null) {
      return "";
    }
    String t = s.trim();
    return t.length() <= max ? t : t.substring(0, max) + "…";
  }

  private static ChaosSshExecutor.Captured runSsh(ChaosBladeEndpoint ep, String remote)
      throws Exception {
    if (LabHostUtil.isLocalLabHost(ep.getTargetHost())) {
      return ChaosSshExecutor.runLocalShellCaptured(remote, null);
    }
    return runCaptured(buildSsh(ep, remote));
  }

  private static void scpTo(ChaosBladeEndpoint ep, File local, String remotePath) throws Exception {
    if (LabHostUtil.isLocalLabHost(ep.getTargetHost())) {
      java.nio.file.Path dest = java.nio.file.Paths.get(remotePath);
      java.nio.file.Path parent = dest.getParent();
      if (parent != null) {
        java.nio.file.Files.createDirectories(parent);
      }
      java.nio.file.Files.copy(
          local.toPath(), dest,
          java.nio.file.StandardCopyOption.REPLACE_EXISTING,
          java.nio.file.StandardCopyOption.COPY_ATTRIBUTES);
      return;
    }
    List<String> cmd = buildScpBase(ep);
    cmd.add(local.getAbsolutePath());
    cmd.add(ep.getSshUser() + "@" + ep.getTargetHost() + ":" + remotePath);
    ChaosSshExecutor.Captured cap = runCaptured(cmd);
    if (cap.exitCode != 0) {
      throw new IllegalStateException(
          "scp to " + ep.label() + " failed: " + trim(cap.output, 400));
    }
  }

  /**
   * Copy remote directory contents into {@code localDir}. Uses tar-over-ssh so we avoid
   * OpenSSH scp rejecting paths that end with {@code /.} ({@code unexpected filename: .}).
   */
  private static void fetchRemoteDir(ChaosBladeEndpoint ep, String remoteDir, File localDir)
      throws Exception {
    String remote = remoteDir == null ? "" : remoteDir.trim();
    while (remote.endsWith("/.") ) {
      remote = remote.substring(0, remote.length() - 2);
    }
    while (remote.endsWith("/")) {
      remote = remote.substring(0, remote.length() - 1);
    }
    if (remote.isEmpty()) {
      throw new IllegalArgumentException("empty remoteDir");
    }
    if (!localDir.exists() && !localDir.mkdirs()) {
      throw new IllegalStateException("cannot create " + localDir.getAbsolutePath());
    }
    if (LabHostUtil.isLocalLabHost(ep.getTargetHost())) {
      ProcessBuilder tarOut = new ProcessBuilder("tar", "-C", remote, "-cf", "-", ".");
      ProcessBuilder tarIn = new ProcessBuilder(
          "tar", "-C", localDir.getAbsolutePath(), "-xf", "-");
      tarOut.redirectError(ProcessBuilder.Redirect.PIPE);
      tarIn.redirectError(ProcessBuilder.Redirect.PIPE);
      Process out = tarOut.start();
      Process in = tarIn.start();
      StringBuilder outErr = new StringBuilder();
      StringBuilder inErr = new StringBuilder();
      Thread tOut = drainAsync(out.getErrorStream(), outErr);
      Thread tIn = drainAsync(in.getErrorStream(), inErr);
      try (java.io.InputStream is = out.getInputStream();
           java.io.OutputStream os = in.getOutputStream()) {
        is.transferTo(os);
      }
      tOut.join(30_000L);
      tIn.join(30_000L);
      int outCode = out.waitFor();
      int inCode = in.waitFor();
      if (outCode != 0 || inCode != 0) {
        throw new IllegalStateException(
            "fetch local " + ep.label() + " failed: tarOut=" + outCode
                + " tarIn=" + inCode
                + " outErr=" + trim(outErr.toString(), 200)
                + " inErr=" + trim(inErr.toString(), 200));
      }
      return;
    }
    List<String> sshCmd = buildSsh(ep,
        "tar -C " + shellQuote(remote) + " -cf - .");
    ProcessBuilder sshPb = new ProcessBuilder(sshCmd);
    ProcessBuilder tarPb = new ProcessBuilder(
        "tar", "-C", localDir.getAbsolutePath(), "-xf", "-");
    // Avoid pipe deadlock: discard stderr while streaming stdout → local tar.
    sshPb.redirectError(ProcessBuilder.Redirect.PIPE);
    tarPb.redirectError(ProcessBuilder.Redirect.PIPE);
    Process ssh = sshPb.start();
    Process tar = tarPb.start();
    StringBuilder sshErr = new StringBuilder();
    StringBuilder tarErr = new StringBuilder();
    Thread tSshErr = drainAsync(ssh.getErrorStream(), sshErr);
    Thread tTarErr = drainAsync(tar.getErrorStream(), tarErr);
    try (java.io.InputStream in = ssh.getInputStream();
         java.io.OutputStream out = tar.getOutputStream()) {
      in.transferTo(out);
    }
    tSshErr.join(30_000L);
    tTarErr.join(30_000L);
    int sshCode = ssh.waitFor();
    int tarCode = tar.waitFor();
    if (sshCode != 0 || tarCode != 0) {
      throw new IllegalStateException(
          "fetch from " + ep.label() + " failed: sshExit=" + sshCode
              + " tarExit=" + tarCode
              + " sshErr=" + trim(sshErr.toString(), 200)
              + " tarErr=" + trim(tarErr.toString(), 200));
    }
  }

  private static Thread drainAsync(java.io.InputStream in, StringBuilder into) {
    Thread t = new Thread(() -> {
      try (BufferedReader r = new BufferedReader(
          new InputStreamReader(in, StandardCharsets.UTF_8))) {
        String line;
        while ((line = r.readLine()) != null) {
          if (into.length() > 0) {
            into.append('\n');
          }
          into.append(line);
          if (into.length() > 4000) {
            into.append("\n…(truncated)");
            break;
          }
        }
      } catch (Exception ignored) {
        // best-effort drain
      }
    }, "host-metrics-stderr-drain");
    t.setDaemon(true);
    t.start();
    return t;
  }

  private static List<String> buildSsh(ChaosBladeEndpoint ep, String remoteCommand) {
    List<String> cmd = new ArrayList<String>();
    cmd.add("ssh");
    cmd.add("-o");
    cmd.add("BatchMode=yes");
    cmd.add("-o");
    cmd.add("StrictHostKeyChecking=accept-new");
    cmd.add("-o");
    cmd.add("ConnectTimeout=15");
    if (ep.getSshPort() > 0) {
      cmd.add("-p");
      cmd.add(String.valueOf(ep.getSshPort()));
    }
    if (ep.getSshIdentityFile() != null && !ep.getSshIdentityFile().isEmpty()) {
      cmd.add("-i");
      cmd.add(ep.getSshIdentityFile());
    }
    cmd.add(ep.getSshUser() + "@" + ep.getTargetHost());
    cmd.add(remoteCommand);
    return cmd;
  }

  private static List<String> buildScpBase(ChaosBladeEndpoint ep) {
    List<String> cmd = new ArrayList<String>();
    cmd.add("scp");
    cmd.add("-o");
    cmd.add("BatchMode=yes");
    cmd.add("-o");
    cmd.add("StrictHostKeyChecking=accept-new");
    cmd.add("-o");
    cmd.add("ConnectTimeout=15");
    if (ep.getSshPort() > 0) {
      cmd.add("-P");
      cmd.add(String.valueOf(ep.getSshPort()));
    }
    if (ep.getSshIdentityFile() != null && !ep.getSshIdentityFile().isEmpty()) {
      cmd.add("-i");
      cmd.add(ep.getSshIdentityFile());
    }
    return cmd;
  }

  private static ChaosSshExecutor.Captured runCaptured(List<String> cmd) throws Exception {
    ProcessBuilder pb = new ProcessBuilder(cmd);
    pb.redirectErrorStream(true);
    Process process = pb.start();
    StringBuilder sb = new StringBuilder();
    try (BufferedReader reader = new BufferedReader(
        new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
      String line;
      while ((line = reader.readLine()) != null) {
        if (sb.length() > 0) {
          sb.append('\n');
        }
        sb.append(line);
        if (sb.length() > 12_000) {
          sb.append("\n…(truncated)");
          while (reader.readLine() != null) {
            /* drain */
          }
          break;
        }
      }
    }
    int code = process.waitFor();
    return new ChaosSshExecutor.Captured(code, sb.toString());
  }

  static List<ChaosBladeEndpoint> resolveEndpoints(ExperimentConfig config) {
    ChaosConfig chaos = config.getChaos();
    List<ChaosBladeEndpoint> out = new ArrayList<ChaosBladeEndpoint>();
    Set<String> seen = new LinkedHashSet<String>();
    if (chaos != null && chaos.getBladeTargets() != null) {
      for (ChaosBladeTarget t : chaos.getBladeTargets()) {
        if (t == null) {
          continue;
        }
        ChaosBladeEndpoint ep = ChaosBladeEndpoint.merge(chaos, t);
        if (ep.getTargetHost() == null || ep.getTargetHost().isEmpty()) {
          continue;
        }
        if (seen.add(ep.getTargetHost())) {
          out.add(new ChaosBladeEndpoint(
              ep.getBladePath(), true, ep.getTargetHost(),
              ep.getSshUser(), ep.getSshPort(), ep.getSshIdentityFile(), ep.getProcessName()));
        }
      }
    }
    if (!out.isEmpty()) {
      return out;
    }
    String user = chaos != null ? chaos.getSshUser() : "root";
    int port = resolveLabSshPort(chaos);
    String identity = chaos != null ? chaos.getSshIdentityFile() : "";
    for (String host : jdbcHosts(config)) {
      if (seen.add(host)) {
        out.add(new ChaosBladeEndpoint("auto", true, host, user, port, identity, ""));
      }
    }
    return out;
  }

  private static List<String> jdbcHosts(ExperimentConfig config) {
    List<String> hosts = new ArrayList<String>();
    if (config.getConnections() == null) {
      return hosts;
    }
    for (ConnectionEndpoint c : config.getConnections()) {
      if (c == null || c.getUrl() == null) {
        continue;
      }
      String url = c.getUrl();
      int start = url.indexOf("://");
      if (start < 0) {
        continue;
      }
      int path = url.indexOf('/', start + 3);
      int q = url.indexOf('?', start + 3);
      int end = url.length();
      if (path >= 0) {
        end = Math.min(end, path);
      }
      if (q >= 0) {
        end = Math.min(end, q);
      }
      String authority = url.substring(start + 3, end);
      for (String piece : authority.split(",")) {
        String h = piece.trim();
        int colon = h.indexOf(':');
        if (colon > 0) {
          h = h.substring(0, colon);
        }
        if (!h.isEmpty() && !hosts.contains(h)) {
          hosts.add(h);
        }
      }
    }
    return hosts;
  }

  static List<String> resolveDataPaths(ExperimentConfig config, ReportConfig report) {
    if (report != null && report.getDataPaths() != null && !report.getDataPaths().isEmpty()) {
      List<String> out = new ArrayList<String>();
      for (String p : report.getDataPaths()) {
        if (p != null && !p.trim().isEmpty()) {
          out.add(p.trim());
        }
      }
      if (!out.isEmpty()) {
        return out;
      }
    }
    String dbId = config.getDatabaseId();
    if (dbId != null && !dbId.trim().isEmpty()) {
      try {
        DbCapability cap = DbCapabilityRegistry.get().get(dbId);
        return new ArrayList<String>(cap.getDataPathsHint());
      } catch (Exception e) {
        log.debug("no data_paths_hint for {}: {}", dbId, e.getMessage());
      }
    }
    return new ArrayList<String>();
  }

  static List<String> resolveAlgorithms(ExperimentConfig config) {
    String dbId = config.getDatabaseId();
    if (dbId != null && !dbId.trim().isEmpty()) {
      try {
        return new ArrayList<String>(
            DbCapabilityRegistry.get().get(dbId).getCompressionAlgorithms());
      } catch (Exception ignored) {
        /* leave empty */
      }
    }
    return new ArrayList<String>();
  }

  static File resolveLocalScript() {
    File fromCwd = walkForScript(new File(".").getAbsoluteFile());
    if (fromCwd != null) {
      return fromCwd;
    }
    String home = System.getenv("HABENCH_HOME");
    if (home != null && !home.trim().isEmpty()) {
      File f = new File(home.trim(), SCRIPT_REL);
      if (f.isFile()) {
        return f.getAbsoluteFile();
      }
    }
    return null;
  }

  private static File walkForScript(File start) {
    File dir = start;
    for (int i = 0; i < 8 && dir != null; i++) {
      File candidate = new File(dir, SCRIPT_REL);
      if (candidate.isFile()) {
        return candidate.getAbsoluteFile();
      }
      candidate = new File(dir, "../" + SCRIPT_REL);
      if (candidate.isFile()) {
        return candidate.getAbsoluteFile();
      }
      dir = dir.getParentFile();
    }
    return null;
  }

  /** Lab nodes use SSH :2233; override with chaos.sshPort or HAB_SSH_PORT. */
  private static int resolveLabSshPort(ChaosConfig chaos) {
    if (chaos != null && chaos.getSshPort() > 0 && chaos.getSshPort() != 22) {
      return chaos.getSshPort();
    }
    String env = System.getenv("HAB_SSH_PORT");
    if (env != null && !env.trim().isEmpty()) {
      try {
        int p = Integer.parseInt(env.trim());
        if (p > 0) {
          return p;
        }
      } catch (NumberFormatException ignored) {
        // fall through
      }
    }
    return 2233;
  }
}
