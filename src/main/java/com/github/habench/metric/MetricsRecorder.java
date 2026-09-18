package com.github.habench.metric;

import java.nio.file.Path;
import java.nio.file.Paths;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Periodically snapshots gauges into the time series store.
 * Optionally persists metrics data to a JSON file at a configurable interval.
 */
public class MetricsRecorder implements Runnable {
  private static final Logger log = LogManager.getLogger(MetricsRecorder.class);

  private final TimeSeriesStore store;
  private final long intervalMs;
  private final long persistIntervalMs;
  private final Path persistPath;
  private volatile boolean running = true;
  private long lastPersistTs = 0;

  /**
   * Creates a MetricsRecorder without persistence.
   */
  public MetricsRecorder(TimeSeriesStore store, long intervalMs) {
    this(store, intervalMs, 0, null);
  }

  /**
   * Creates a MetricsRecorder with optional periodic persistence.
   *
   * @param store            the time series store
   * @param intervalMs       flush interval (metrics snapshot period)
   * @param persistIntervalMs persistence interval in ms (0 or negative to disable)
   * @param persistPath      path to the JSON file for persistence
   */
  public MetricsRecorder(TimeSeriesStore store, long intervalMs,
                         long persistIntervalMs, Path persistPath) {
    this.store = store;
    this.intervalMs = intervalMs;
    this.persistIntervalMs = persistIntervalMs;
    this.persistPath = persistPath;
  }

  public void stop() {
    running = false;
  }

  /**
   * Performs one final persist (if enabled) — call before shutdown.
   */
  public void flushPersist() {
    if (persistPath == null || persistIntervalMs <= 0) {
      return;
    }
    try {
      store.persistToFile(persistPath);
      log.info("MetricsRecorder final persist to {}", persistPath);
    } catch (Exception e) {
      log.warn("MetricsRecorder final persist failed: {}", e.getMessage());
    }
  }

  @Override
  public void run() {
    while (running) {
      try {
        Thread.sleep(intervalMs);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return;
      }
      long nowNanos = System.currentTimeMillis() * 1_000_000L;
      BenchmarkMetrics.flushToStore(store, nowNanos);

      if (persistPath != null && persistIntervalMs > 0) {
        long now = System.currentTimeMillis();
        if (now - lastPersistTs >= persistIntervalMs) {
          try {
            store.persistToFile(persistPath);
            lastPersistTs = now;
          } catch (Exception e) {
            log.warn("MetricsRecorder persist failed: {}", e.getMessage());
          }
        }
      }
    }
  }
}
