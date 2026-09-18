package com.github.habench.ui.api;

import java.util.ArrayList;
import java.util.List;

public class TimeSeriesDtos {
  public static class QueryRequest {
    public long start_nanos;
    public long end_nanos;
    public long sample_nanos;
    public List<QuerySpec> queries = new ArrayList<QuerySpec>();
  }

  public static class QuerySpec {
    public String name;
    /** Optional downsample reducer: avg (default), last, max, sum. */
    public String aggregation;
  }

  public static class QueryResponse {
    public List<QueryResult> results = new ArrayList<QueryResult>();
  }

  public static class QueryResult {
    public QuerySpec query;
    public List<DataPointDto> datapoints = new ArrayList<DataPointDto>();
  }

  public static class DataPointDto {
    public long timestamp_nanos;
    public double value;

    public DataPointDto(long timestampNanos, double value) {
      this.timestamp_nanos = timestampNanos;
      this.value = value;
    }
  }
}
