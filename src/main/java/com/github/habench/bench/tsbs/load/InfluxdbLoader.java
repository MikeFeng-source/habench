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

package com.github.habench.bench.tsbs.load;

import com.github.habench.bench.tsbs.ShigSchema;
import com.github.habench.bench.tsbs.TsbsAccounting;
import com.github.habench.bench.tsbs.TsbsFormat;
import com.github.habench.bench.tsbs.TsbsRuntime;
import com.github.habench.bench.tsbs.model.TsbsLine;
import com.github.habench.bench.tsbs.model.TsbsLineParser;
import com.github.habench.bench.util.JdbcEndpointManager;
import com.github.habench.control.experiment.TsbsConfig;
import com.github.habench.metric.TsbsMetrics;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * TSBS cpu-only load for InfluxDB 3.x via line protocol ({@code /api/v3/write_lp}).
 * <p>
 * One reader thread converts rows to LP; {@code workers} writer threads POST batches
 * concurrently (previously single-threaded ≈1 write_lp/s ≈ batchSize rows/s).
 */
public final class InfluxdbLoader implements TsbsLoader {
  private static final Logger log = LogManager.getLogger(InfluxdbLoader.class);
  private static final String TABLE = "cpu";
  private static final String[] TAG_KEYS = {
      "hostname", "region", "datacenter", "rack", "os", "arch", "team", "service",
      "service_version", "service_environment"
  };
  /** Poison pill — writer threads exit when they take this. */
  private static final List<String> POISON = new ArrayList<String>(0);

  @Override
  public void load(File dataFile, TsbsConfig cfg, JdbcEndpointManager jdbc, TsbsStopSignal stop)
      throws Exception {
    long started = System.currentTimeMillis();
    AtomicLong rowsLoaded = new AtomicLong();
    AtomicLong metricsLoaded = new AtomicLong();
    long lastReport = started;
    long lastReportRows = 0;

    Map<String, String> tagsByDevice = new HashMap<String, String>();
    int batchSize = Math.max(1, cfg.getBatchSize());
    int workers = Math.max(1, cfg.getWorkers());
    // Bound queue so a slow Influx cannot unbounded-buffer the whole dataset in RAM.
    int queueCap = Math.max(workers * 4, 8);
    BlockingQueue<List<String>> queue = new ArrayBlockingQueue<List<String>>(queueCap);
    AtomicReference<Exception> writerError = new AtomicReference<Exception>();

    ExecutorService pool = Executors.newFixedThreadPool(workers, r -> {
      Thread t = new Thread(r, "tsbs-influx-write");
      t.setDaemon(true);
      return t;
    });
    for (int i = 0; i < workers; i++) {
      pool.submit(new WriterTask(cfg, jdbc, queue, writerError, stop));
    }

    List<String> pendingLines = new ArrayList<String>(batchSize);
    try (BufferedReader reader = new BufferedReader(new InputStreamReader(
        new FileInputStream(dataFile), StandardCharsets.UTF_8))) {
      String line;
      while (stop.running() && (line = reader.readLine()) != null) {
        rethrowWriterError(writerError);
        if (line.isEmpty()) {
          continue;
        }
        TsbsLine parsed = TsbsLineParser.parse(line);
        if (parsed.getSqlType() == TsbsFormat.CREATE_TABLE) {
          tagsByDevice.put(parsed.getDevice(), parsed.getSqlPayload());
          continue;
        }
        if (parsed.getSqlType() == TsbsFormat.INSERT) {
          String tags = tagsByDevice.get(parsed.getDevice());
          if (tags == null) {
            tags = "('host_0','','','','','','','','','')";
          }
          pendingLines.add(toLineProtocol(
              parsed.getSqlPayload(), tags, cfg.getColumns(),
              ShigSchema.tableForDevice(parsed.getDevice())));
          metricsLoaded.addAndGet(Math.max(0, parsed.getFieldCount() - 1));
          long rows = rowsLoaded.incrementAndGet();
          if (pendingLines.size() >= batchSize) {
            enqueueBatch(queue, pendingLines, stop, writerError);
            pendingLines = new ArrayList<String>(batchSize);
          }
          long now = System.currentTimeMillis();
          if (now - lastReport >= cfg.getReportingPeriodSec() * 1000L) {
            reportRates(rows, metricsLoaded.get(), now - started, now - lastReport,
                rows - lastReportRows);
            lastReport = now;
            lastReportRows = rows;
          }
        }
      }
    } catch (Exception e) {
      writerError.compareAndSet(null, e);
      throw e;
    } finally {
      try {
        if (!pendingLines.isEmpty() && stop.running() && writerError.get() == null) {
          enqueueBatch(queue, pendingLines, stop, writerError);
        }
      } catch (Exception e) {
        writerError.compareAndSet(null, e);
      }
      // Signal writers to stop.
      for (int i = 0; i < workers; i++) {
        try {
          queue.put(POISON);
        } catch (InterruptedException ie) {
          Thread.currentThread().interrupt();
          break;
        }
      }
      pool.shutdown();
      try {
        if (!pool.awaitTermination(30, TimeUnit.MINUTES)) {
          pool.shutdownNow();
        }
      } catch (InterruptedException ie) {
        pool.shutdownNow();
        Thread.currentThread().interrupt();
      }
    }
    rethrowWriterError(writerError);

    long totalRows = rowsLoaded.get();
    long totalMetrics = metricsLoaded.get();
    long elapsedSec = Math.max(1, (System.currentTimeMillis() - started) / 1000);
    double rowRate = totalRows / (double) elapsedSec;
    double metricRate = totalMetrics / (double) elapsedSec;
    TsbsMetrics.recordRows(totalRows, rowRate);
    TsbsMetrics.recordMetrics(totalMetrics, metricRate);
    log.info("TSBS InfluxDB load done: {} rows in {}s (mean {} rows/s, writers={})",
        totalRows, elapsedSec, String.format("%.1f", rowRate), workers);
  }

  private static void enqueueBatch(BlockingQueue<List<String>> queue, List<String> batch,
      TsbsStopSignal stop, AtomicReference<Exception> writerError) throws Exception {
    List<String> copy = new ArrayList<String>(batch);
    while (stop.running()) {
      rethrowWriterError(writerError);
      if (queue.offer(copy, 200, TimeUnit.MILLISECONDS)) {
        return;
      }
    }
  }

  private static void rethrowWriterError(AtomicReference<Exception> writerError) throws Exception {
    Exception err = writerError.get();
    if (err != null) {
      throw err;
    }
  }

  private static final class WriterTask implements Runnable {
    private final TsbsConfig cfg;
    private final JdbcEndpointManager jdbc;
    private final BlockingQueue<List<String>> queue;
    private final AtomicReference<Exception> writerError;
    private final TsbsStopSignal stop;

    WriterTask(TsbsConfig cfg, JdbcEndpointManager jdbc, BlockingQueue<List<String>> queue,
        AtomicReference<Exception> writerError, TsbsStopSignal stop) {
      this.cfg = cfg;
      this.jdbc = jdbc;
      this.queue = queue;
      this.writerError = writerError;
      this.stop = stop;
    }

    @Override
    public void run() {
      try {
        while (true) {
          List<String> batch = queue.take();
          if (batch == POISON) {
            return;
          }
          if (!stop.running() || writerError.get() != null) {
            continue;
          }
          long batchStart = System.nanoTime();
          flushLines(cfg, jdbc, batch);
          TsbsAccounting.recordInserts(cfg, batch.size());
          TsbsRuntime.paceAfterBatch(batch.size(), batchStart);
        }
      } catch (InterruptedException ie) {
        Thread.currentThread().interrupt();
      } catch (Exception e) {
        writerError.compareAndSet(null, e);
        log.warn("Influx write worker failed: {}", e.getMessage());
      }
    }
  }

  private static void flushLines(TsbsConfig cfg, JdbcEndpointManager jdbc, List<String> lines)
      throws Exception {
    if (lines.isEmpty()) {
      return;
    }
    StringBuilder body = new StringBuilder(lines.size() * 128);
    for (int i = 0; i < lines.size(); i++) {
      if (i > 0) {
        body.append('\n');
      }
      body.append(lines.get(i));
    }
    InfluxSqlExecutor.writeLineProtocol(jdbc.getEndpoints(), cfg.getDbName(), body.toString());
  }

  /**
   * Convert KaiwuDB-style insert payload + tag tuple to Influx line protocol (precision=ms).
   * Insert: {@code (tsMs,m1,...,mN,'hostname')}; tags: {@code ('h','region',...)}.
   */
  public static String toLineProtocol(String insertPayload, String tagTuple, int columns) {
    return toLineProtocol(insertPayload, tagTuple, columns, "cpu");
  }

  public static String toLineProtocol(String insertPayload, String tagTuple, int columns,
      String measurement) {
    String payload = insertPayload.trim();
    if (payload.startsWith("(") && payload.endsWith(")")) {
      payload = payload.substring(1, payload.length() - 1);
    }
    List<String> parts = splitCsv(payload);
    if (parts.isEmpty()) {
      throw new IllegalArgumentException("empty insert payload");
    }
    String tsMs = parts.get(0).trim();
    // drop trailing hostname literal from insert
    int metricEnd = parts.size() - 1;
    if (metricEnd < 1) {
      throw new IllegalArgumentException("insert payload missing metrics: " + insertPayload);
    }
    List<String> tagVals = splitCsv(stripParens(tagTuple));
    String[] shigCols = ShigSchema.columns(measurement);
    String table = shigCols != null ? measurement : TABLE;
    StringBuilder lp = new StringBuilder(table);
    for (int i = 0; i < TAG_KEYS.length && i < tagVals.size(); i++) {
      String v = unquote(tagVals.get(i));
      if (v == null || v.isEmpty()) {
        continue;
      }
      lp.append(',').append(escapeTag(TAG_KEYS[i])).append('=').append(escapeTag(v));
    }
    lp.append(' ');
    String[] metricNames = shigCols != null ? shigCols : metricNames(columns);
    int metricCount = Math.min(metricNames.length, metricEnd - 1);
    for (int i = 0; i < metricCount; i++) {
      if (i > 0) {
        lp.append(',');
      }
      lp.append(escapeTag(metricNames[i])).append('=').append(parts.get(i + 1).trim()).append('i');
    }
    lp.append(' ').append(tsMs);
    return lp.toString();
  }

  /** @deprecated retained for unit tests that assert timestamp wrapping; prefer {@link #toLineProtocol}. */
  public static String toInfluxValues(String tuple) {
    String inner = tuple.trim();
    if (!inner.startsWith("(") || !inner.endsWith(")")) {
      return tuple;
    }
    inner = inner.substring(1, inner.length() - 1);
    int comma = inner.indexOf(',');
    if (comma < 0) {
      return tuple;
    }
    String ts = inner.substring(0, comma).trim();
    String rest = inner.substring(comma + 1);
    return "(to_timestamp_millis(" + ts + ")," + rest + ")";
  }

  private static String[] metricNames(int columns) {
    int groups = Math.max(1, columns / 10);
    String[] names = new String[groups * 10];
    int idx = 0;
    for (int i = 1; i <= groups; i++) {
      names[idx++] = "usage_user" + i;
      names[idx++] = "usage_system" + i;
      names[idx++] = "usage_idle" + i;
      names[idx++] = "usage_nice" + i;
      names[idx++] = "usage_iowait" + i;
      names[idx++] = "usage_irq" + i;
      names[idx++] = "usage_softirq" + i;
      names[idx++] = "usage_steal" + i;
      names[idx++] = "usage_guest" + i;
      names[idx++] = "usage_guest_nice" + i;
    }
    return names;
  }

  private static String stripParens(String value) {
    String v = value != null ? value.trim() : "";
    if (v.startsWith("(") && v.endsWith(")")) {
      return v.substring(1, v.length() - 1);
    }
    return v;
  }

  private static String unquote(String value) {
    if (value == null) {
      return "";
    }
    String v = value.trim();
    if (v.length() >= 2 && v.charAt(0) == '\'' && v.charAt(v.length() - 1) == '\'') {
      return v.substring(1, v.length() - 1);
    }
    return v;
  }

  private static String escapeTag(String value) {
    StringBuilder sb = new StringBuilder(value.length() + 4);
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      if (c == ',' || c == '=' || c == ' ' || c == '\\') {
        sb.append('\\');
      }
      sb.append(c);
    }
    return sb.toString();
  }

  /** Split on commas outside single quotes. */
  static List<String> splitCsv(String inner) {
    List<String> parts = new ArrayList<String>();
    if (inner == null || inner.isEmpty()) {
      return parts;
    }
    StringBuilder cur = new StringBuilder();
    boolean inQuote = false;
    for (int i = 0; i < inner.length(); i++) {
      char c = inner.charAt(i);
      if (c == '\'') {
        inQuote = !inQuote;
        cur.append(c);
      } else if (c == ',' && !inQuote) {
        parts.add(cur.toString());
        cur.setLength(0);
      } else {
        cur.append(c);
      }
    }
    parts.add(cur.toString());
    return parts;
  }

  private static void reportRates(long rows, long metrics, long elapsedMs, long periodMs,
      long periodRows) {
    double periodSec = Math.max(1.0, periodMs / 1000.0);
    double totalSec = Math.max(1.0, elapsedMs / 1000.0);
    TsbsMetrics.recordRows(rows, periodRows / periodSec);
    TsbsMetrics.recordMetrics(metrics, metrics / totalSec);
  }
}
