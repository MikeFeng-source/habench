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

package com.github.habench.bench.jmeter;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.lang.ProcessBuilder.Redirect;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.bench.spi.DriverStatus;
import com.github.habench.bench.spi.HaQuiesceable;
import com.github.habench.bench.spi.LoadContext;
import com.github.habench.bench.spi.LoadDriver;
import com.github.habench.control.experiment.ConnectionEndpoint;
import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.control.experiment.JmeterConfig;
import com.github.habench.control.experiment.PhaseConfig;
import com.github.habench.metric.BenchmarkMetrics;
import com.github.habench.metric.JmeterMetrics;

/**
 * Launches Apache JMeter non-GUI against a vendored kwjdbc-svt {@code plan.jmx}.
 * Implements {@link HaQuiesceable} via SIGSTOP/SIGCONT on the JMeter process.
 */
public class JMeterLoadDriver implements LoadDriver, HaQuiesceable {
  private static final Logger log = LogManager.getLogger(JMeterLoadDriver.class);

  private final String scene;
  private final AtomicReference<Process> processRef = new AtomicReference<Process>();
  private volatile DriverStatus status;
  private volatile Thread logPump;
  private volatile JMeterJtlTailer jtlTailer;
  private volatile Thread jtlThread;
  private volatile File resultDir;
  private volatile File jtlFile;
  private volatile boolean quiesced;

  public JMeterLoadDriver(String scene) {
    this.scene = JMeterScenes.normalize(scene);
    this.status = new DriverStatus(this.scene, DriverStatus.Phase.IDLE, "ready");
  }

  @Override
  public String id() {
    return scene;
  }

  @Override
  public void prepare(LoadContext ctx) throws Exception {
    JmeterConfig cfg = resolveConfig(ctx);
    JmeterMetrics.reset(scene);
    JmeterMetrics.setPhase("PREPARING");
    BenchmarkMetrics.setMode(BenchmarkMetrics.Mode.JMETER);
    status = new DriverStatus(id(), DriverStatus.Phase.PREPARING, "jmeter prepare");

    File jmeterHome = JMeterPaths.resolveJmeterHome(cfg);
    File jmx = JMeterPaths.resolveJmx(cfg, scene);
    File seed = JMeterPaths.resolveSeedConfPath(cfg);
    File libDir = JMeterPaths.resolveLibDir(cfg);
    if (!jmx.isFile()) {
      throw new IllegalStateException("plan.jmx not found: " + jmx.getAbsolutePath());
    }
    if (!seed.isDirectory()) {
      throw new IllegalStateException("seedConfPath not found: " + seed.getAbsolutePath());
    }
    if (JMeterScenes.SHIG.equals(scene)) {
      String db = ctx.getExperiment().getDatabaseId();
      if (db != null && !db.trim().isEmpty() && !"kaiwudb".equalsIgnoreCase(db.trim())) {
        throw new IllegalStateException(
            "JMeter shig plan.jmx is KaiwuDB-only. For " + db.trim()
                + " set driver.type=tsbs and tsbs.useCase=shig"
                + " (tables cnc, electmeter, tighten).");
      }
    }
    requireJar(libDir, "kaiwudb-svt-sampler-1.2.0-SNAPSHOT.jar");
    requireJar(libDir, "kaiwudb-jdbc-2.1.0.jar");
    if (JMeterScenes.SGCC.equals(scene)) {
      String sample = cfg.getSampleDataFile();
      if (sample == null || sample.trim().isEmpty() || !new File(sample.trim()).isFile()) {
        throw new IllegalStateException(
            "sgcc requires experiment.driver.jmeter.sampleDataFile pointing to data.csv "
                + "(user.write.sample_data); webapp reads are optional");
      }
    }
    if (cfg.isInstallExtJars()) {
      installExtJars(jmeterHome, libDir);
    }
    if (cfg.isRunSetup()) {
      runSetup(cfg, seed);
    }

    resultDir = JMeterPaths.resolveResultDir(cfg, scene);
    if (!resultDir.exists() && !resultDir.mkdirs()) {
      throw new IllegalStateException("cannot create resultDir: " + resultDir);
    }
    jtlFile = new File(resultDir, "result.jtl");
    if (jtlFile.exists()) {
      Files.delete(jtlFile.toPath());
    }

    JmeterMetrics.setPhase("READY");
    status = new DriverStatus(id(), DriverStatus.Phase.IDLE, "jmeter ready");
    log.info("JMeterLoadDriver prepare scene={} jmx={} seed={} jmeterHome={}",
        scene, jmx.getAbsolutePath(), seed.getAbsolutePath(), jmeterHome.getAbsolutePath());
  }

  @Override
  public void start(LoadContext ctx) throws Exception {
    if (processRef.get() != null) {
      throw new IllegalStateException("jmeter driver already running for " + scene);
    }
    JmeterConfig cfg = resolveConfig(ctx);
    File jmeterHome = JMeterPaths.resolveJmeterHome(cfg);
    File jmx = JMeterPaths.resolveJmx(cfg, scene);
    File seed = JMeterPaths.resolveSeedConfPath(cfg);
    if (resultDir == null) {
      resultDir = JMeterPaths.resolveResultDir(cfg, scene);
      resultDir.mkdirs();
    }
    if (jtlFile == null) {
      jtlFile = new File(resultDir, "result.jtl");
    }

    Map<String, String> props = buildProps(ctx, cfg, seed);
    List<String> cmd = new ArrayList<String>();
    cmd.add(JMeterPaths.jmeterBin(jmeterHome).getAbsolutePath());
    cmd.add("-n");
    cmd.add("-t");
    cmd.add(jmx.getAbsolutePath());
    cmd.add("-l");
    cmd.add(jtlFile.getAbsolutePath());
    cmd.add("-j");
    cmd.add(new File(resultDir, "jmeter.log").getAbsolutePath());
    for (Map.Entry<String, String> e : props.entrySet()) {
      cmd.add("-J" + e.getKey() + "=" + e.getValue());
    }

    ProcessBuilder pb = new ProcessBuilder(cmd);
    pb.directory(resultDir);
    pb.redirectErrorStream(true);
    pb.environment().put("JMETER_HOME", jmeterHome.getAbsolutePath());
    log.info("JMeterLoadDriver starting: {}", String.join(" ", cmd));
    Process proc = pb.start();
    processRef.set(proc);
    quiesced = false;
    JmeterMetrics.setPhase("RUNNING");
    status = new DriverStatus(id(), DriverStatus.Phase.RUNNING, "jmeter running");
    BenchmarkMetrics.setMode(BenchmarkMetrics.Mode.JMETER);

    logPump = new Thread(new Runnable() {
      @Override
      public void run() {
        try (BufferedReader r = new BufferedReader(
            new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
          String line;
          while ((line = r.readLine()) != null) {
            log.info("[jmeter:{}] {}", scene, line);
            JmeterMetrics.setMessage(line);
          }
        } catch (Exception e) {
          log.debug("jmeter log pump ended: {}", e.toString());
        }
      }
    }, "jmeter-log-" + scene);
    logPump.setDaemon(true);
    logPump.start();

    jtlTailer = new JMeterJtlTailer(jtlFile, 2000L);
    jtlThread = new Thread(jtlTailer, "jmeter-jtl-" + scene);
    jtlThread.setDaemon(true);
    jtlThread.start();

    Thread watcher = new Thread(new Runnable() {
      @Override
      public void run() {
        try {
          int code = proc.waitFor();
          if (processRef.get() == proc) {
            if (code == 0) {
              JmeterMetrics.setPhase("STOPPED");
              status = new DriverStatus(id(), DriverStatus.Phase.STOPPED, "jmeter exited 0");
            } else {
              JmeterMetrics.setPhase("FAILED");
              status = new DriverStatus(id(), DriverStatus.Phase.FAILED,
                  "jmeter exited " + code);
              log.error("JMeter process exited with code {}", code);
            }
          }
        } catch (InterruptedException ie) {
          Thread.currentThread().interrupt();
        }
      }
    }, "jmeter-wait-" + scene);
    watcher.setDaemon(true);
    watcher.start();
  }

  @Override
  public void stop() {
    Process proc = processRef.getAndSet(null);
    if (jtlTailer != null) {
      jtlTailer.requestStop();
    }
    if (proc == null) {
      JmeterMetrics.setPhase("STOPPED");
      status = new DriverStatus(id(), DriverStatus.Phase.STOPPED, "stopped");
      return;
    }
    if (quiesced) {
      try {
        resumeProcess(proc);
      } catch (Exception e) {
        log.warn("resume before stop failed: {}", e.toString());
      }
      quiesced = false;
    }
    log.info("JMeterLoadDriver stopping scene={}", scene);
    // JMeter non-GUI: create shutdown file next to bin, or destroy process tree.
    try {
      File home = null;
      try {
        home = JMeterPaths.resolveJmeterHome(new JmeterConfig());
      } catch (Exception ignore) {
        // fall through to destroy
      }
      if (home != null) {
        File shutdown = new File(home, "bin/shutdown.sh");
        if (shutdown.isFile()) {
          new ProcessBuilder(shutdown.getAbsolutePath())
              .redirectOutput(Redirect.DISCARD)
              .redirectError(Redirect.DISCARD)
              .start()
              .waitFor(5, TimeUnit.SECONDS);
        }
      }
      if (!proc.waitFor(Math.max(5, 15), TimeUnit.SECONDS)) {
        proc.destroy();
        if (!proc.waitFor(10, TimeUnit.SECONDS)) {
          proc.destroyForcibly();
        }
      }
    } catch (Exception e) {
      log.warn("jmeter stop: {}", e.toString());
      proc.destroyForcibly();
    }
    JmeterMetrics.setPhase("STOPPED");
    status = new DriverStatus(id(), DriverStatus.Phase.STOPPED, "stopped");
  }

  @Override
  public DriverStatus status() {
    Process proc = processRef.get();
    if (proc != null && !proc.isAlive()
        && status.getPhase() == DriverStatus.Phase.RUNNING) {
      status = new DriverStatus(id(), DriverStatus.Phase.FAILED, "jmeter process died");
      JmeterMetrics.setPhase("FAILED");
    }
    return status;
  }

  @Override
  public void quiesce(int drainTimeoutMs) throws Exception {
    Process proc = processRef.get();
    if (proc == null || !proc.isAlive()) {
      return;
    }
    log.info("JMeterLoadDriver quiesce scene={} (SIGSTOP, drain hint {}ms)", scene, drainTimeoutMs);
    signalProcess(proc, "STOP");
    quiesced = true;
    if (drainTimeoutMs > 0) {
      Thread.sleep(Math.min(drainTimeoutMs, 5000));
    }
  }

  @Override
  public void resume() {
    Process proc = processRef.get();
    if (proc == null || !quiesced) {
      quiesced = false;
      return;
    }
    try {
      resumeProcess(proc);
      log.info("JMeterLoadDriver resumed scene={} (SIGCONT)", scene);
    } catch (Exception e) {
      log.warn("JMeterLoadDriver resume failed: {}", e.toString());
    }
    quiesced = false;
  }

  private void resumeProcess(Process proc) throws Exception {
    signalProcess(proc, "CONT");
  }

  private static void signalProcess(Process proc, String signal) throws Exception {
    long pid = processPid(proc);
    if (pid <= 0) {
      throw new IllegalStateException("cannot resolve jmeter pid for SIG" + signal);
    }
    int code = new ProcessBuilder("kill", "-" + signal, Long.toString(pid))
        .redirectOutput(Redirect.DISCARD)
        .redirectError(Redirect.DISCARD)
        .start()
        .waitFor();
    if (code != 0) {
      throw new IllegalStateException("kill -" + signal + " " + pid + " exited " + code);
    }
  }

  private static long processPid(Process proc) {
    try {
      // Java 9+ Process.pid()
      return ((Number) Process.class.getMethod("pid").invoke(proc)).longValue();
    } catch (ReflectiveOperationException e) {
      return -1L;
    }
  }

  private Map<String, String> buildProps(LoadContext ctx, JmeterConfig cfg, File seed) {
    LinkedHashMap<String, String> props = new LinkedHashMap<String, String>();
    ExperimentConfig exp = ctx.getExperiment();
    ConnectionEndpoint primary = firstConnection(exp);
    String url = primary != null && primary.getUrl() != null ? primary.getUrl() : "";
    String user = primary != null && primary.getUser() != null ? primary.getUser() : "root";
    String password = primary != null && primary.getPassword() != null ? primary.getPassword() : "";
    String dbName = JMeterScenes.defaultDbName(scene);

    props.put("user.db.url", url);
    props.put("user.db.user", user);
    props.put("user.db.password", password);
    props.put("user.db.name", dbName);
    props.put("db_name", dbName);
    props.put("db_user", user);
    props.put("db_password", password);
    props.put("user.seed_conf_path", seed.getAbsolutePath());

    int durationSec = resolveDurationSec(exp);
    if (durationSec > 0) {
      props.put("user.write.duration", Integer.toString(durationSec));
      props.put("user.read.duration", Integer.toString(durationSec));
    }

    if (JMeterScenes.SGCC.equals(scene) && cfg.getSampleDataFile() != null
        && !cfg.getSampleDataFile().trim().isEmpty()) {
      props.put("user.write.sample_data", new File(cfg.getSampleDataFile().trim()).getAbsolutePath());
    }

    if (cfg.getProps() != null) {
      for (Map.Entry<String, String> e : cfg.getProps().entrySet()) {
        if (e.getKey() != null && e.getValue() != null) {
          props.put(e.getKey(), e.getValue());
        }
      }
    }
    return props;
  }

  private static int resolveDurationSec(ExperimentConfig exp) {
    if (exp == null || exp.getPhases() == null) {
      return 60;
    }
    PhaseConfig p = exp.getPhases();
    int total = Math.max(0, p.getWarmingUpSec()) + Math.max(0, p.getSteadySec())
        + Math.max(0, p.getPostSteadySec());
    if (exp.getChaos() != null && exp.getChaos().isEnabled()) {
      // Keep JMeter alive through recovery window.
      total += Math.max(0, p.getRecoveryTimeoutSec());
    }
    return Math.max(30, total);
  }

  private static ConnectionEndpoint firstConnection(ExperimentConfig exp) {
    if (exp == null || exp.getConnections() == null || exp.getConnections().isEmpty()) {
      return null;
    }
    return exp.getConnections().get(0);
  }

  private void runSetup(JmeterConfig cfg, File seed) throws Exception {
    File setup = JMeterPaths.resolveSetupScript(cfg, scene);
    if (!setup.isFile()) {
      if (JMeterScenes.SGCC.equals(scene)) {
        log.info("sgcc has no setup.sh under resources; skipping DDL seed generation");
        return;
      }
      throw new IllegalStateException("setup.sh not found: " + setup.getAbsolutePath());
    }
    log.info("Running scenario setup: {}", setup.getAbsolutePath());
    ProcessBuilder pb = new ProcessBuilder("bash", setup.getAbsolutePath());
    pb.directory(setup.getParentFile());
    pb.redirectErrorStream(true);
    Process p = pb.start();
    try (BufferedReader r = new BufferedReader(
        new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
      String line;
      while ((line = r.readLine()) != null) {
        log.info("[setup:{}] {}", scene, line);
      }
    }
    int code = p.waitFor();
    if (code != 0) {
      throw new IllegalStateException("setup.sh exited " + code + " for " + scene);
    }
  }

  private static void installExtJars(File jmeterHome, File libDir) throws Exception {
    File ext = new File(jmeterHome, "lib/ext");
    if (!ext.isDirectory() && !ext.mkdirs()) {
      throw new IllegalStateException("cannot create " + ext);
    }
    copyJar(libDir, ext, "kaiwudb-svt-sampler-1.2.0-SNAPSHOT.jar");
    copyJar(libDir, ext, "kaiwudb-jdbc-2.1.0.jar");
  }

  private static void copyJar(File libDir, File ext, String name) throws Exception {
    File src = new File(libDir, name);
    File dst = new File(ext, name);
    if (dst.isFile() && dst.length() == src.length()) {
      return;
    }
    Files.copy(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING);
    log.info("Installed JMeter ext jar: {}", dst.getAbsolutePath());
  }

  private static void requireJar(File libDir, String name) {
    File f = new File(libDir, name);
    if (!f.isFile()) {
      throw new IllegalStateException("missing " + f.getAbsolutePath()
          + " — run third_party/kwjdbc-svt/scripts/sync-jars.sh");
    }
  }

  private static JmeterConfig resolveConfig(LoadContext ctx) {
    if (ctx.getExperiment() == null || ctx.getExperiment().getDriver() == null) {
      return new JmeterConfig();
    }
    JmeterConfig cfg = ctx.getExperiment().getDriver().getJmeter();
    return cfg != null ? cfg : new JmeterConfig();
  }
}
