package com.github.habench.metric;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

/**
 * In-memory time series store (ts.DB simplified for single-node benchmark driver).
 *
 * <p>Supports optional JSON-based persistence: call {@link #snapshotAll()} to capture
 * all data as serializable map, and {@link #loadAll(Map)} to restore from a previous
 * snapshot.
 */
public class TimeSeriesStore {
  /**
   * Per-series ring capacity. Experiment ingest samples ~every 2s; 43200 ≈ 24h,
   * enough for 8h HA runs plus prepare/warmup without dropping the early window.
   */
  private static final int MAX_POINTS_PER_SERIES = 43_200;
  private static final Gson GSON = new GsonBuilder().create();

  private final ConcurrentHashMap<String, ArrayList<DataPoint>> series =
      new ConcurrentHashMap<String, ArrayList<DataPoint>>();

  public void record(String name, long timestampNanos, double value) {
    ArrayList<DataPoint> points = series.computeIfAbsent(name, k -> new ArrayList<DataPoint>());
    synchronized (points) {
      points.add(new DataPoint(timestampNanos, value));
      if (points.size() > MAX_POINTS_PER_SERIES) {
        points.remove(0);
      }
    }
  }

  /** How to reduce multiple samples inside one time bucket. */
  public enum Aggregation {
    AVG,
    LAST,
    MAX,
    SUM;

    public static Aggregation parse(String raw) {
      if (raw == null || raw.trim().isEmpty()) {
        return AVG;
      }
      String value = raw.trim().toLowerCase();
      if ("last".equals(value)) {
        return LAST;
      }
      if ("max".equals(value)) {
        return MAX;
      }
      if ("sum".equals(value)) {
        return SUM;
      }
      return AVG;
    }
  }

  public List<DataPoint> query(String name, long startNanos, long endNanos, long sampleNanos) {
    return query(name, startNanos, endNanos, sampleNanos, Aggregation.AVG);
  }

  public List<DataPoint> query(String name, long startNanos, long endNanos, long sampleNanos,
      Aggregation aggregation) {
    ArrayList<DataPoint> points = series.get(name);
    if (points == null) {
      return Collections.emptyList();
    }
    ArrayList<DataPoint> filtered = new ArrayList<DataPoint>();
    synchronized (points) {
      for (DataPoint p : points) {
        if (p.timestampNanos >= startNanos && p.timestampNanos < endNanos) {
          filtered.add(p);
        }
      }
    }
    if (sampleNanos <= 0 || filtered.isEmpty()) {
      return filtered;
    }
    return downsample(filtered, sampleNanos,
        aggregation != null ? aggregation : Aggregation.AVG);
  }

  private List<DataPoint> downsample(List<DataPoint> points, long sampleNanos,
      Aggregation aggregation) {
    LinkedHashMap<Long, Double> buckets = new LinkedHashMap<Long, Double>();
    LinkedHashMap<Long, Integer> counts = new LinkedHashMap<Long, Integer>();
    for (DataPoint p : points) {
      long bucket = (p.timestampNanos / sampleNanos) * sampleNanos;
      Double current = buckets.get(bucket);
      Integer count = counts.get(bucket);
      if (current == null) {
        buckets.put(bucket, p.value);
        counts.put(bucket, 1);
        continue;
      }
      switch (aggregation) {
        case LAST:
          buckets.put(bucket, p.value);
          break;
        case MAX:
          buckets.put(bucket, Math.max(current, p.value));
          break;
        case SUM:
          buckets.put(bucket, current + p.value);
          break;
        case AVG:
        default:
          buckets.put(bucket, current + p.value);
          counts.put(bucket, count + 1);
          break;
      }
      if (aggregation != Aggregation.AVG) {
        counts.put(bucket, count + 1);
      }
    }
    ArrayList<DataPoint> result = new ArrayList<DataPoint>();
    for (Map.Entry<Long, Double> e : buckets.entrySet()) {
      double value = e.getValue();
      if (aggregation == Aggregation.AVG) {
        int count = counts.get(e.getKey());
        value = value / count;
      }
      result.add(new DataPoint(e.getKey(), value));
    }
    return result;
  }

  public Map<String, Double> latestValues() {
    LinkedHashMap<String, Double> latest = new LinkedHashMap<String, Double>();
    for (Map.Entry<String, ArrayList<DataPoint>> e : series.entrySet()) {
      synchronized (e.getValue()) {
        if (!e.getValue().isEmpty()) {
          latest.put(e.getKey(), e.getValue().get(e.getValue().size() - 1).value);
        }
      }
    }
    return latest;
  }

  // ---- Persistence support (optional, JSON-based) ----

  /**
   * Returns a snapshot of all series as a plain map suitable for serialization.
   * Each entry maps series name → list of [timestampNanos, value] pairs.
   */
  public Map<String, List<DataPointDto>> snapshotAll() {
    LinkedHashMap<String, List<DataPointDto>> result = new LinkedHashMap<String, List<DataPointDto>>();
    for (Map.Entry<String, ArrayList<DataPoint>> e : series.entrySet()) {
      ArrayList<DataPointDto> points = new ArrayList<DataPointDto>();
      synchronized (e.getValue()) {
        for (DataPoint p : e.getValue()) {
          points.add(new DataPointDto(p.timestampNanos, p.value));
        }
      }
      result.put(e.getKey(), points);
    }
    return result;
  }

  /**
   * Loads a previously snapshotted map into the store (appends to existing data).
   */
  public void loadAll(Map<String, List<DataPointDto>> data) {
    if (data == null) {
      return;
    }
    for (Map.Entry<String, List<DataPointDto>> e : data.entrySet()) {
      ArrayList<DataPoint> points = series.computeIfAbsent(e.getKey(),
          k -> new ArrayList<DataPoint>());
      synchronized (points) {
        for (DataPointDto dto : e.getValue()) {
          points.add(new DataPoint(dto.timestampNanos, dto.value));
        }
        // Trim to max capacity
        while (points.size() > MAX_POINTS_PER_SERIES) {
          points.remove(0);
        }
      }
    }
  }

  /**
   * Writes a full snapshot of all series to a JSON file.
   * Uses atomic write via temp file + rename.
   */
  public void persistToFile(Path path) throws Exception {
    Map<String, List<DataPointDto>> snapshot = snapshotAll();
    String json = GSON.toJson(snapshot);
    Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
    Files.write(tmp, json.getBytes(StandardCharsets.UTF_8));
    Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
  }

  /**
   * Reads a previously persisted JSON file and loads all series into the store.
   */
  public void restoreFromFile(Path path) throws Exception {
    if (!Files.exists(path)) {
      return;
    }
    String json = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    java.lang.reflect.Type type = new TypeToken<Map<String, List<DataPointDto>>>() {}.getType();
    Map<String, List<DataPointDto>> data = GSON.fromJson(json, type);
    if (data != null) {
      loadAll(data);
    }
  }

  /** Drop all series (call when a new experiment starts so batch runs do not bleed). */
  public void clear() {
    series.clear();
  }

  /**
   * DTO for serialization — avoids exposing internal DataPoint class with public fields
   * to Gson's reflective serializer and makes the JSON format self-describing.
   */
  public static final class DataPointDto {
    public final long timestampNanos;
    public final double value;

    public DataPointDto(long timestampNanos, double value) {
      this.timestampNanos = timestampNanos;
      this.value = value;
    }
  }
}
