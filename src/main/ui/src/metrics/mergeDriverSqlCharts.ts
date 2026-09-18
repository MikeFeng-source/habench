import type { MetricsChartPoint } from "../metrics/chartTypes";
import { DRIVER_SQL_METRICS } from "./driverSqlConstants";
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

function mergeSeries(
  byTs: Map<number, MetricsChartPoint>,
  pts: { timestamp_nanos: number; value: number }[],
  key: string,
  formatChartTime: (ms: number) => string,
) {
  for (const p of pts) {
    const ms = Math.floor(p.timestamp_nanos / 1_000_000);
    const row = byTs.get(ms) ?? { t: formatChartTime(ms), ts: ms };
    row[key] = roundMetric(p.value);
    byTs.set(ms, row);
  }
}

function findPoints(results: RawResult[], name: string) {
  const r = results.find((x) => x.query?.name === name);
  return (r?.datapoints ?? []).map((p) => ({
    timestamp_nanos: p.timestamp_nanos ?? p.timestampNanos ?? 0,
    value: p.value,
  }));
}

function sorted(byTs: Map<number, MetricsChartPoint>): MetricsChartPoint[] {
  return Array.from(byTs.entries()).sort((a, b) => a[0] - b[0]).map(([, v]) => v);
}

export function buildDriverSqlCharts(
  results: RawResult[],
  formatChartTime: (ms: number) => string,
): { throughput: MetricsChartPoint[]; latency: MetricsChartPoint[]; byteTraffic: MetricsChartPoint[] } {
  const throughput = new Map<number, MetricsChartPoint>();
  mergeSeries(throughput, findPoints(results, DRIVER_SQL_METRICS.select), "select", formatChartTime);
  mergeSeries(throughput, findPoints(results, DRIVER_SQL_METRICS.insert), "insert", formatChartTime);
  mergeSeries(throughput, findPoints(results, DRIVER_SQL_METRICS.update), "update", formatChartTime);
  mergeSeries(throughput, findPoints(results, DRIVER_SQL_METRICS.delete), "delete", formatChartTime);

  const latency = new Map<number, MetricsChartPoint>();
  mergeSeries(latency, findPoints(results, DRIVER_SQL_METRICS.latencyMax), "max", formatChartTime);

  const byteTraffic = new Map<number, MetricsChartPoint>();
  mergeSeries(byteTraffic, findPoints(results, DRIVER_SQL_METRICS.bytesIn), "bytesIn", formatChartTime);
  mergeSeries(byteTraffic, findPoints(results, DRIVER_SQL_METRICS.bytesOut), "bytesOut", formatChartTime);

  return {
    throughput: sorted(throughput),
    latency: sorted(latency),
    byteTraffic: sorted(byteTraffic),
  };
}
