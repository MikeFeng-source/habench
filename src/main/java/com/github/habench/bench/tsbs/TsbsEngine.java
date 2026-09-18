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

package com.github.habench.bench.tsbs;

import com.github.habench.bench.spi.LoadContext;
import com.github.habench.bench.tsbs.generate.TsbsDataGenerator;
import com.github.habench.bench.tsbs.load.TsbsLoader;
import com.github.habench.bench.tsbs.load.TsbsLoaders;
import com.github.habench.bench.tsbs.load.TsbsStopSignal;
import com.github.habench.bench.util.JdbcConnectionResolver;
import com.github.habench.bench.util.JdbcEndpointManager;
import com.github.habench.control.experiment.ConnectionEndpoint;
import com.github.habench.control.experiment.TsbsConfig;
import com.github.habench.metric.MetricFormat;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** In-process TSBS generate + load (Java port of external tsbs Go tools). */
public final class TsbsEngine {
  private static final Logger log = LogManager.getLogger(TsbsEngine.class);
  private static final Pattern JDBC_HOST = Pattern.compile("://([^:/]+)");
  private static final Pattern JDBC_PORT = Pattern.compile(":[0-9]+/");

  private TsbsEngine() {}

  public static void generateIfNeeded(LoadContext ctx, TsbsConfig cfg, File dataFile)
      throws Exception {
    applyConnectionDefaults(ctx, cfg);
    TsbsTarget target = TsbsTarget.parse(cfg.getTarget());
    if (!cfg.isGenerateData()) {
      if (!dataFile.isFile()) {
        throw new IllegalStateException("TSBS data file not found: " + dataFile.getAbsolutePath()
            + " (set generateData: true or provide dataFile)");
      }
      return;
    }
    log.info("TSBS Java generate target={} useCase={} scale={} -> {}",
        target.id(), cfg.getUseCase(), cfg.getScale(), dataFile.getAbsolutePath());
    TsbsDataGenerator.generate(cfg, target, dataFile);
  }

  public static void load(LoadContext ctx, TsbsConfig cfg, File dataFile, TsbsStopSignal stop)
      throws Exception {
    applyConnectionDefaults(ctx, cfg);
    JdbcEndpointManager jdbc = JdbcConnectionResolver.resolveManager(ctx.getExperiment());
    TsbsLoader loader = TsbsLoaders.resolve(cfg);
    log.info("TSBS Java load target={} file={} db={}",
        cfg.getTarget(), dataFile.getAbsolutePath(), cfg.getDbName());
    loader.load(dataFile, cfg, jdbc, stop);
  }

  public static File resolveDataFile(TsbsConfig cfg) {
    if (cfg.getDataFile() != null && !cfg.getDataFile().trim().isEmpty()) {
      return new File(absolutize(cfg.getDataFile().trim()));
    }
    String runDir = System.getProperty("habench.run.dir", ".");
    String name = String.format("tsbs-%s-scale%d-seed%d.dat",
        cfg.getUseCase(), cfg.getScale(), cfg.getSeed());
    return new File(runDir, name);
  }

  public static void applyConnectionDefaults(LoadContext ctx, TsbsConfig cfg) {
    if (ctx.getExperiment() == null || ctx.getExperiment().getConnections() == null
        || ctx.getExperiment().getConnections().isEmpty()) {
      return;
    }
    List<ConnectionEndpoint> endpoints = ctx.getExperiment().getConnections();
    if (cfg.getMeHosts() == null || cfg.getMeHosts().isEmpty()) {
      List<String> hosts = new ArrayList<String>();
      List<Integer> ports = new ArrayList<Integer>();
      for (ConnectionEndpoint ep : endpoints) {
        hosts.add(parseHost(ep.getUrl()));
        ports.add(parsePort(ep.getUrl(), 26257));
      }
      cfg.setMeHosts(hosts);
      cfg.setMePorts(ports);
      ConnectionEndpoint first = endpoints.get(0);
      if (cfg.getQueryHost() == null || cfg.getQueryHost().isEmpty()) {
        cfg.setQueryHost(parseHost(first.getUrl()));
        cfg.setQueryPort(parsePort(first.getUrl(), 26257));
      }
    }
    ConnectionEndpoint ep = endpoints.get(0);
    if (cfg.getUser() == null || cfg.getUser().isEmpty()) {
      cfg.setUser(ep.getUser() != null ? ep.getUser() : "root");
    }
    if (cfg.getPassword() == null) {
      cfg.setPassword(ep.getPassword() != null ? ep.getPassword() : "");
    }
  }

  public static double sampleProgressRowsPerSec(long rows, long elapsedMs) {
    if (elapsedMs <= 0) {
      return 0;
    }
    return MetricFormat.round1(rows * 1000.0 / elapsedMs);
  }

  private static String parseHost(String jdbcUrl) {
    if (jdbcUrl == null) {
      return "127.0.0.1";
    }
    Matcher m = JDBC_HOST.matcher(jdbcUrl);
    return m.find() ? m.group(1) : "127.0.0.1";
  }

  private static int parsePort(String jdbcUrl, int defaultPort) {
    if (jdbcUrl == null) {
      return defaultPort;
    }
    Matcher m = JDBC_PORT.matcher(jdbcUrl);
    if (m.find()) {
      String token = m.group();
      return Integer.parseInt(token.substring(1, token.length() - 1));
    }
    return defaultPort;
  }

  private static String absolutize(String path) {
    File file = new File(path);
    return file.isAbsolute() ? path : file.getAbsolutePath();
  }
}
