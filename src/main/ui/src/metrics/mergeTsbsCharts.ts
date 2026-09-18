import type { MetricsChartPoint } from "../metrics/chartTypes";
import { roundMetric } from "./formatMetric";

function findPoints(
  results: { query: { name: string }; datapoints: { timestamp_nanos: number; value: number }[] }[],
  name: string,
) {
  return results.find((r) => r.query.name === name)?.datapoints ?? [];
}

function mergeSeries(
  results: { query: { name: string }; datapoints: { timestamp_nanos: number; value: number }[] }[],
  series: { metric: string; key: string }[],
  formatChartTime: (ms: number) => string,
): MetricsChartPoint[] {
  const byTs = new Map<number, MetricsChartPoint>();
  for (const { metric, key } of series) {
    for (const p of findPoints(results, metric)) {
      const ms = Math.floor(p.timestamp_nanos / 1_000_000);
      const row = byTs.get(ms) ?? { t: formatChartTime(ms), ts: ms };
      row[key] = key === "workers" ? p.value : roundMetric(p.value);
      byTs.set(ms, row);
    }
  }
  return Array.from(byTs.entries())
    .sort((a, b) => a[0] - b[0])
    .map(([, v]) => v);
}

export function buildTsbsCharts(
  results: { query: { name: string }; datapoints: { timestamp_nanos: number; value: number }[] }[],
  formatChartTime: (ms: number) => string,
) {
  const throughput = mergeSeries(
    results,
    [
      { metric: "bmsql.tsbs.rows.per_sec", key: "rowsPerSec" },
      { metric: "bmsql.tsbs.metrics.per_sec", key: "metricsPerSec" },
    ],
    formatChartTime,
  );
  const cumulative = mergeSeries(
    results,
    [
      { metric: "bmsql.tsbs.rows.total", key: "rowsTotal" },
      { metric: "bmsql.tsbs.metrics.total", key: "metricsTotal" },
    ],
    formatChartTime,
  );
  const workers = mergeSeries(
    results,
    [{ metric: "bmsql.tsbs.workers", key: "workers" }],
    formatChartTime,
  );
  return { throughput, cumulative, workers };
}
