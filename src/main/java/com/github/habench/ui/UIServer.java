package com.github.habench.ui;

import java.util.EnumSet;

import javax.servlet.DispatcherType;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.servlet.FilterHolder;
import org.eclipse.jetty.servlet.ServletContextHandler;
import org.eclipse.jetty.servlet.ServletHolder;

import com.github.habench.metric.BenchmarkMetrics;
import com.github.habench.metric.MetricsRecorder;
import com.github.habench.metric.TimeSeriesStore;
import com.github.habench.ui.api.ChaosScenariosServlet;
import com.github.habench.ui.api.ClusterConfigServlet;
import com.github.habench.ui.api.DriverStatementsServlet;
import com.github.habench.ui.api.ClusterTsQueryServlet;
import com.github.habench.ui.api.ExperimentCurrentServlet;
import com.github.habench.ui.api.ExperimentStartServlet;
import com.github.habench.ui.api.ExperimentStartYamlServlet;
import com.github.habench.ui.api.ExperimentStateIngestServlet;
import com.github.habench.ui.api.ExperimentStatusServlet;
import com.github.habench.ui.api.MetricsIngestServlet;
import com.github.habench.ui.api.StaticAssetServlet;
import com.github.habench.ui.api.StatusSnapshotServlet;
import com.github.habench.ui.api.TimeSeriesQueryServlet;
import com.github.habench.ui.api.UiResourceServlet;

/**
 * Self-contained monitoring UI server (no Prometheus/Grafana required).
 *
 * <p>Supports optional metrics persistence to a JSON file. If a {@code metricsStorePath}
 * is provided, metrics are periodically persisted and restored on startup.
 */
public class UIServer {
  private static final Logger log = LogManager.getLogger(UIServer.class);

  /** Default persistence interval: every 5 minutes. */
  private static final long DEFAULT_PERSIST_INTERVAL_MS = 300_000L;

  private final Server server;
  private final TimeSeriesStore store;
  private final UiServerConfig config;
  private Thread recorderThread;
  private MetricsRecorder recorder;

  public UIServer(int port) throws Exception {
    this(new UiServerConfig(UiServerConfig.DEFAULT_BIND, port, null, null));
  }

  public UIServer(int port, java.nio.file.Path metricsStorePath) throws Exception {
    this(new UiServerConfig(UiServerConfig.DEFAULT_BIND, port, null, metricsStorePath));
  }

  public UIServer(UiServerConfig config) throws Exception {
    this.config = config;
    this.store = new TimeSeriesStore();
    UiServerConfigHolder.register(config);
    UiMetricsHub.registerStore(this.store);

    if (config.getMetricsStorePath() != null) {
      try {
        store.restoreFromFile(config.getMetricsStorePath());
        log.info("UIServer restored metrics from {}", config.getMetricsStorePath());
      } catch (Exception e) {
        log.warn("UIServer failed to restore metrics from {}: {}",
            config.getMetricsStorePath(), e.getMessage());
      }
    }

    this.server = new Server();
    ServerConnector connector = new ServerConnector(server);
    connector.setHost(config.getBindHost());
    connector.setPort(config.getPort());
    server.addConnector(connector);
    ServletContextHandler context = new ServletContextHandler(ServletContextHandler.NO_SESSIONS);
    context.setContextPath("/");
    server.setHandler(context);

    context.addFilter(new FilterHolder(new ApiAuthFilter(config)), "/api/*",
        EnumSet.of(DispatcherType.REQUEST));

    StaticAssetServlet indexServlet = new StaticAssetServlet("ui/index.html", "text/html;charset=UTF-8");
    StaticAssetServlet bundleServlet = new StaticAssetServlet("ui/bundle.js", "application/javascript");
    UiResourceServlet uiAssets = new UiResourceServlet();
    context.addServlet(new ServletHolder(indexServlet), "/");
    context.addServlet(new ServletHolder(indexServlet), "/index.html");
    context.addServlet(new ServletHolder(indexServlet), "/ui/index.html");
    context.addServlet(new ServletHolder(bundleServlet), "/bundle.js");
    context.addServlet(new ServletHolder(bundleServlet), "/ui/bundle.js");
    // Webpack async chunks (publicPath: auto may request /ui/*.js or /*.js).
    context.addServlet(new ServletHolder(uiAssets), "/ui/*");
    context.addServlet(new ServletHolder(uiAssets), "*.js");
    context.addServlet(new ServletHolder(new StatusSnapshotServlet()), "/api/status/snapshot");
    context.addServlet(new ServletHolder(new TimeSeriesQueryServlet(store)), "/api/ts/query");
    context.addServlet(new ServletHolder(new ClusterTsQueryServlet()), "/api/cluster/ts/query");
    context.addServlet(new ServletHolder(new ClusterConfigServlet()), "/api/cluster/config");
    context.addServlet(new ServletHolder(new DriverStatementsServlet()), "/api/driver/statements");
    context.addServlet(new ServletHolder(new ExperimentCurrentServlet()), "/api/experiments/current");
    context.addServlet(new ServletHolder(new ExperimentStatusServlet()), "/api/experiments/status");
    context.addServlet(new ServletHolder(new ExperimentStartServlet()), "/api/experiments/start");
    context.addServlet(new ServletHolder(new ExperimentStartYamlServlet()), "/api/experiments/start-yaml");
    context.addServlet(new ServletHolder(new ExperimentStateIngestServlet()), "/api/experiments/ingest");
    context.addServlet(new ServletHolder(new MetricsIngestServlet()), "/api/metrics/ingest");
    context.addServlet(new ServletHolder(new ChaosScenariosServlet()), "/api/chaos/scenarios");
  }

  public UiServerConfig getConfig() {
    return config;
  }

  public TimeSeriesStore getStore() {
    return store;
  }

  public void start() throws Exception {
    // While a remote experiment JVM is ingesting, do not pad jdbc/bmsql driver
    // gauges with zeros — downsample averages would pull chart TPS below the card.
    BenchmarkMetrics.setIdleDriverPadAllowed(new java.util.function.BooleanSupplier() {
      @Override
      public boolean getAsBoolean() {
        return !UiMetricsHub.isIngestedSnapshotFresh();
      }
    });

    long persistInterval = config.getMetricsStorePath() != null ? DEFAULT_PERSIST_INTERVAL_MS : 0;
    recorder = new MetricsRecorder(store, 10_000, persistInterval, config.getMetricsStorePath());
    recorderThread = new Thread(recorder, "bmsql-metrics-recorder");
    recorderThread.setDaemon(true);
    recorderThread.start();

    server.start();
    log.info("habench UI started: http://{}:{}/ (token_writes={})",
        config.getBindHost(), server.getURI().getPort(), config.writeApisRequireToken());
    if (config.getMetricsStorePath() != null) {
      log.info("Metrics persistence enabled: {} (interval={}ms)",
          config.getMetricsStorePath(), persistInterval);
    }
  }

  public void stop() throws Exception {
    if (recorder != null) {
      recorder.stop();
    }
    if (recorderThread != null) {
      recorderThread.interrupt();
      recorderThread.join(2000);
    }
    if (recorder != null) {
      recorder.flushPersist();
    }
    server.stop();
  }

  public void join() throws InterruptedException {
    server.join();
  }

  public int getPort() {
    return server.getURI() != null ? server.getURI().getPort() : -1;
  }
}
