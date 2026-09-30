package com.github.habench.metric;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

/**
 * Per-SQL statement statistics collected at the benchmark driver (JDBC client).
 * <p>
 * SQL text is fingerprinted ({@link #normalizeSql}) so bulk INSERT/UPDATE with
 * distinct literals collapse to one key — otherwise TSBS-scale loads explode
 * cardinality and blow up UI ingest JSON serialization.
 */
public final class JdbcStatementMetrics {
  private static final Pattern WS = Pattern.compile("\\s+");
  private static final Pattern SBTEST_TABLE = Pattern.compile("sbtest\\d+", Pattern.CASE_INSENSITIVE);
  /** Collapse string literals so each unique VALUES(...) batch does not become a new key. */
  private static final Pattern STRING_LIT = Pattern.compile("'([^']|'')*'");
  /** Collapse numeric / scientific literals (timestamps, metrics, ids). */
  private static final Pattern NUM_LIT =
      Pattern.compile("(?<![\\w.])[-+]?\\d+(?:\\.\\d+)?(?:[eE][-+]?\\d+)?(?![\\w.])");
  /**
   * Hard cap on distinct fingerprints retained for the driver statements table.
   * Extra shapes roll into {@link #OVERFLOW_KEY}.
   */
  static final int MAX_DISTINCT_SQL = 2_000;
  /** Max rows returned by {@link #snapshotRows()} (UI / ingest). */
  static final int MAX_SNAPSHOT_ROWS = 200;
  static final String OVERFLOW_KEY = "__sql_cardinality_overflow__";

  private static final ConcurrentHashMap<String, Stat> stats = new ConcurrentHashMap<String, Stat>();
  private static volatile boolean implicitTransactions = true;

  private static long lastSelectTotal;
  private static long lastInsertTotal;
  private static long lastUpdateTotal;
  private static long lastDeleteTotal;
  private static long lastBytesInTotal;
  private static long lastBytesOutTotal;
  private static long bytesInTotal;
  private static long bytesOutTotal;
  /** Wall clock of last {@link #flushToStore}; used so rates track real interval (ingest≈2s, UI recorder=10s). */
  private static volatile long lastFlushMs;

  private static final IntervalLatency selectInterval = new IntervalLatency();
  private static final IntervalLatency insertInterval = new IntervalLatency();
  private static final IntervalLatency updateInterval = new IntervalLatency();
  private static final IntervalLatency deleteInterval = new IntervalLatency();

  private JdbcStatementMetrics() {}

  public static void setImplicitTransactions(boolean value) {
    implicitTransactions = value;
  }

  public static void reset() {
    stats.clear();
    lastSelectTotal = 0;
    lastInsertTotal = 0;
    lastUpdateTotal = 0;
    lastDeleteTotal = 0;
    lastBytesInTotal = 0;
    lastBytesOutTotal = 0;
    bytesInTotal = 0;
    bytesOutTotal = 0;
    lastFlushMs = System.currentTimeMillis();
    selectInterval.reset();
    insertInterval.reset();
    updateInterval.reset();
    deleteInterval.reset();
  }

  public static String normalizeSql(String sql) {
    if (sql == null) {
      return "";
    }
    String oneLine = WS.matcher(sql.trim()).replaceAll(" ");
    oneLine = SBTEST_TABLE.matcher(oneLine).replaceAll("sbtest?");
    oneLine = STRING_LIT.matcher(oneLine).replaceAll("?");
    oneLine = NUM_LIT.matcher(oneLine).replaceAll("?");
    // Keep keys bounded even after fingerprinting (very wide column lists, etc.).
    if (oneLine.length() > 512) {
      return oneLine.substring(0, 512);
    }
    return oneLine;
  }

  public static void record(String sql, long latencyMs, boolean error, int rowsAffected) {
    record(sql, latencyMs, error, rowsAffected, estimateSqlBytesIn(sql), 0L);
  }

  public static void record(String sql, long latencyMs, boolean error, int rowsAffected,
      long bytesIn, long bytesOut) {
    if (sql == null || sql.isEmpty()) {
      return;
    }
    String key = normalizeSql(sql);
    Stat stat = stats.get(key);
    if (stat == null) {
      // Cap distinct fingerprints; further new shapes share one overflow bucket.
      if (stats.size() >= MAX_DISTINCT_SQL) {
        key = OVERFLOW_KEY;
        Stat overflow = stats.get(OVERFLOW_KEY);
        if (overflow == null) {
          Stat created = new Stat(OVERFLOW_KEY, SqlCategory.OTHER);
          Stat existing = stats.putIfAbsent(OVERFLOW_KEY, created);
          overflow = existing != null ? existing : created;
        }
        stat = overflow;
      } else {
        Stat created = new Stat(key, classify(key));
        Stat existing = stats.putIfAbsent(key, created);
        stat = existing != null ? existing : created;
      }
    }
    stat.record(latencyMs, error, rowsAffected, bytesIn, bytesOut);
    if (!error) {
      bytesInTotal += Math.max(0L, bytesIn);
      bytesOutTotal += Math.max(0L, bytesOut);
      switch (stat.category) {
        case SELECT:
          selectInterval.record(latencyMs);
          break;
        case INSERT:
          insertInterval.record(latencyMs);
          break;
        case UPDATE:
          updateInterval.record(latencyMs);
          break;
        case DELETE:
          deleteInterval.record(latencyMs);
          break;
        default:
          break;
      }
    }
  }

  private static SqlCategory classify(String sql) {
    String upper = sql.trim().toUpperCase();
    if (upper.startsWith("SELECT")) {
      return SqlCategory.SELECT;
    }
    if (upper.startsWith("INSERT")) {
      return SqlCategory.INSERT;
    }
    if (upper.startsWith("UPDATE")) {
      return SqlCategory.UPDATE;
    }
    if (upper.startsWith("DELETE")) {
      return SqlCategory.DELETE;
    }
    return SqlCategory.OTHER;
  }

  private static long categorySuccessTotal(SqlCategory category) {
    long total = 0;
    for (Stat stat : stats.values()) {
      if (stat.category == category) {
        total += stat.successCount.get();
      }
    }
    return total;
  }

  public static long estimateSqlBytesIn(String sql) {
    if (sql == null || sql.isEmpty()) {
      return 0L;
    }
    return sql.getBytes(StandardCharsets.UTF_8).length;
  }

  /**
   * Snapshot per-interval SQL rates into the time series store.
   * <p>
   * Count / byte series are <strong>per second</strong>
   * ({@code delta / elapsedSec}), matching {@code jdbc.driver.tps} units.
   * Elapsed time is measured from the previous flush so 2s ingest and 10s UI
   * recorder both produce correct rates (no hardcoded {@code / 10}).
   * <p>
   * For insert-only Sysbench, {@code driver.sql.insert.count} ≈ TPS.
   * Mixed OLTP may show SQL ops/s &gt; TPS (multiple statements per transaction).
   */
  public static void flushToStore(TimeSeriesStore store, long timestampNanos) {
    long nowMs = System.currentTimeMillis();
    double elapsedSec = lastFlushMs > 0
        ? Math.max(0.001, (nowMs - lastFlushMs) / 1000.0)
        : 1.0;
    lastFlushMs = nowMs;

    long selectTotal = categorySuccessTotal(SqlCategory.SELECT);
    long insertTotal = categorySuccessTotal(SqlCategory.INSERT);
    long updateTotal = categorySuccessTotal(SqlCategory.UPDATE);
    long deleteTotal = categorySuccessTotal(SqlCategory.DELETE);

    long selectDelta = Math.max(0L, selectTotal - lastSelectTotal);
    long insertDelta = Math.max(0L, insertTotal - lastInsertTotal);
    long updateDelta = Math.max(0L, updateTotal - lastUpdateTotal);
    long deleteDelta = Math.max(0L, deleteTotal - lastDeleteTotal);
    lastSelectTotal = selectTotal;
    lastInsertTotal = insertTotal;
    lastUpdateTotal = updateTotal;
    lastDeleteTotal = deleteTotal;

    store.record("driver.sql.select.count", timestampNanos,
        MetricFormat.round1(selectDelta / elapsedSec));
    store.record("driver.sql.insert.count", timestampNanos,
        MetricFormat.round1(insertDelta / elapsedSec));
    store.record("driver.sql.update.count", timestampNanos,
        MetricFormat.round1(updateDelta / elapsedSec));
    store.record("driver.sql.delete.count", timestampNanos,
        MetricFormat.round1(deleteDelta / elapsedSec));

    long bytesInDelta = Math.max(0L, bytesInTotal - lastBytesInTotal);
    long bytesOutDelta = Math.max(0L, bytesOutTotal - lastBytesOutTotal);
    lastBytesInTotal = bytesInTotal;
    lastBytesOutTotal = bytesOutTotal;
    store.record("driver.sql.bytesin", timestampNanos,
        MetricFormat.round1(bytesInDelta / elapsedSec));
    store.record("driver.sql.bytesout", timestampNanos,
        MetricFormat.round1(bytesOutDelta / elapsedSec));

    double overallLatMs = Math.max(
        Math.max(selectInterval.takeMaxMs(), insertInterval.takeMaxMs()),
        Math.max(updateInterval.takeMaxMs(), deleteInterval.takeMaxMs()));
    // Max latency in the flush interval, stored in milliseconds (UI subtitle: ms).
    store.record("driver.sql.latency.max", timestampNanos,
        MetricFormat.round1(overallLatMs));
    store.record("driver.sql.latency.max.select", timestampNanos,
        MetricFormat.round1(selectInterval.takeMaxMs()));
    store.record("driver.sql.latency.max.insert", timestampNanos,
        MetricFormat.round1(insertInterval.takeMaxMs()));
    store.record("driver.sql.latency.max.update", timestampNanos,
        MetricFormat.round1(updateInterval.takeMaxMs()));
    store.record("driver.sql.latency.max.delete", timestampNanos,
        MetricFormat.round1(deleteInterval.takeMaxMs()));
  }

  public static List<Map<String, Object>> snapshotRows() {
    return snapshotRows(MAX_SNAPSHOT_ROWS);
  }

  /**
   * @param limit max rows to return; {@code <= 0} means unlimited (tests / local dump).
   */
  public static List<Map<String, Object>> snapshotRows(int limit) {
    List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
    for (Stat stat : stats.values()) {
      long count = stat.successCount.get();
      long failed = stat.failedCount.get();
      // Keep failed-only fingerprints (e.g. CRDB Payment type errors) so reports
      // still show which statements never succeeded.
      if (count <= 0 && failed <= 0) {
        continue;
      }
      LinkedHashMap<String, Object> row = new LinkedHashMap<String, Object>();
      row.put("id", stat.sql);
      row.put("query", stat.sql);
      row.put("app", "habench");
      row.put("user", "driver");
      row.put("database", "");
      row.put("implicitTxn", implicitTransactions);
      row.put("count", count);
      row.put("failedCount", failed);
      row.put("retries", 0);
      row.put("rowsMean", MetricFormat.round1(stat.meanRows()));
      row.put("statementType", stat.category.name());
      row.put("serviceLatMs", MetricFormat.round1(stat.meanLatencyMs()));
      rows.add(row);
    }
    Collections.sort(rows, new Comparator<Map<String, Object>>() {
      @Override
      public int compare(Map<String, Object> a, Map<String, Object> b) {
        // Prefer highest latency, then highest count — useful when truncating.
        double av = ((Number) a.get("serviceLatMs")).doubleValue();
        double bv = ((Number) b.get("serviceLatMs")).doubleValue();
        int byLat = Double.compare(bv, av);
        if (byLat != 0) {
          return byLat;
        }
        long ac = ((Number) a.get("count")).longValue();
        long bc = ((Number) b.get("count")).longValue();
        return Long.compare(bc, ac);
      }
    });
    if (limit > 0 && rows.size() > limit) {
      return new ArrayList<Map<String, Object>>(rows.subList(0, limit));
    }
    return rows;
  }

  /** Visible for tests / diagnostics. */
  public static int distinctSqlCount() {
    return stats.size();
  }

  private enum SqlCategory {
    SELECT, INSERT, UPDATE, DELETE, OTHER
  }

  /** Max latency observed within one flush interval (10s). */
  private static final class IntervalLatency {
    private volatile double maxMs;

    synchronized void record(long latencyMs) {
      maxMs = Math.max(maxMs, Math.max(0, latencyMs));
    }

    synchronized double takeMaxMs() {
      double value = maxMs;
      maxMs = 0;
      return value;
    }

    synchronized void reset() {
      maxMs = 0;
    }
  }

  private static final class Stat {
    final String sql;
    final SqlCategory category;
    final AtomicLong successCount = new AtomicLong();
    final AtomicLong failedCount = new AtomicLong();
    private volatile double latencySumMs;
    private volatile long rowsSum;

    Stat(String sql, SqlCategory category) {
      this.sql = sql;
      this.category = category;
    }

    synchronized void record(long latencyMs, boolean error, int rowsAffected, long bytesIn,
        long bytesOut) {
      if (error) {
        failedCount.incrementAndGet();
        return;
      }
      successCount.incrementAndGet();
      latencySumMs += Math.max(0, latencyMs);
      rowsSum += Math.max(0, rowsAffected);
    }

    double meanLatencyMs() {
      long c = successCount.get();
      return c > 0 ? latencySumMs / c : 0;
    }

    double meanRows() {
      long c = successCount.get();
      return c > 0 ? (double) rowsSum / c : 0;
    }
  }
}
