package com.github.habench.metric;

public class DataPoint {
  public final long timestampNanos;
  public final double value;

  public DataPoint(long timestampNanos, double value) {
    this.timestampNanos = timestampNanos;
    this.value = value;
  }
}
