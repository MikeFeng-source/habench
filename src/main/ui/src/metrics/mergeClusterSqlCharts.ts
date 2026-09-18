import {
  CLUSTER_SQL_METRICS,
  buildClusterSqlLatencyQueries,
  buildClusterSqlOverviewQueries,
} from "./clusterSqlConstants";
import type { MetricsChartPoint } from "../metrics/chartTypes";
import { roundMetric } from "./formatMetric";

interface RawPoint {
  timestamp_nanos?: number;
  timestampNanos?: number;
  value: number;
}

interface RawResult {
  query?: { name?: string };
  datapoints?: RawPoint[];
}

export function normalizeClusterTsResults(results: RawResult[]): RawResult[] {
  return results.map((r) => ({
    query: r.query,
    datapoints: (r.datapoints ?? []).map((p) => ({
      timestamp_nanos: p.timestamp_nanos ?? p.timestampNanos ?? 0,
      value: p.value,
    })),
  }));
}

function mergeSeries(
  byTs: Map<number, MetricsChartPoint>,
  pts: { timestamp_nanos: number; value: number }[],
  key: string,
  formatChartTime: (ms: number) => string,
) {
  for (const p of pts) {
    const ms = Math.floor(p.timestamp_nanos / 1_000_000);
    const row = byTs.get(ms) ?? { t: formatChartTime(ms) };
    row[key] = roundMetric(p.value);
    byTs.set(ms, row);
  }
}

function findPoints(results: RawResult[], name: string) {
  const r = results.find((x) => x.query?.name === name);
  return (r?.datapoints ?? []) as { timestamp_nanos: number; value: number }[];
}

function sorted(byTs: Map<number, MetricsChartPoint>): MetricsChartPoint[] {
  return Array.from(byTs.entries()).sort((a, b) => a[0] - b[0]).map(([, v]) => v);
}

export function buildClusterSqlCharts(
  results: RawResult[],
  formatChartTime: (ms: number) => string,
): { throughput: MetricsChartPoint[]; latency: MetricsChartPoint[] } {
  const norm = normalizeClusterTsResults(results);
  const throughput = new Map<number, MetricsChartPoint>();
  mergeSeries(throughput, findPoints(norm, CLUSTER_SQL_METRICS.select), "select", formatChartTime);
  mergeSeries(throughput, findPoints(norm, CLUSTER_SQL_METRICS.insert), "insert", formatChartTime);
  mergeSeries(throughput, findPoints(norm, CLUSTER_SQL_METRICS.update), "update", formatChartTime);
  mergeSeries(throughput, findPoints(norm, CLUSTER_SQL_METRICS.delete), "delete", formatChartTime);

  const latency = new Map<number, MetricsChartPoint>();
  mergeSeries(latency, findPoints(norm, CLUSTER_SQL_METRICS.latencyP99), "p99", formatChartTime);
  // cluster ts/query may return duration in seconds; display as ms
  for (const row of latency.values()) {
    if (typeof row.p99 === "number") {
      row.p99 = roundMetric(row.p99 * 1000);
    }
  }

  return { throughput: sorted(throughput), latency: sorted(latency) };
}

export { buildClusterSqlOverviewQueries, buildClusterSqlLatencyQueries };
