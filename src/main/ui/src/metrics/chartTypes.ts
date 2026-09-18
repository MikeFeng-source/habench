export interface MetricsChartPoint {
  t: string;
  /** Epoch ms for numeric X-axis (time-window domain). */
  ts?: number;
  [key: string]: string | number | undefined;
}

/** Lookback window applied to monitor charts (matches /api/ts/query range). */
export interface ChartTimeWindow {
  startMs: number;
  endMs: number;
  rangeMs: number;
}
