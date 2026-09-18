import type { MetricsChartPoint } from "../metrics/chartTypes";
import { roundMetric } from "./formatMetric";
import {
  JDBC_ERRORS,
  JDBC_TPS,
  SB_TX_TYPES,
  jdbcTxCount,
  jdbcTxLatency,
} from "./sysbenchConstants";

type DataPoint = { timestamp_nanos: number; value: number };

type TsResult = {
  query: { name: string };
  datapoints: DataPoint[];
};

function findPoints(results: TsResult[], name: string): DataPoint[] {
  return results.find((r) => r.query.name === name)?.datapoints ?? [];
}

function mergeSeries(
  byTs: Map<number, MetricsChartPoint>,
  pts: DataPoint[],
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

/**
 * Convert a monotonic cumulative counter into a per-second rate so it can be
 * charted like TPS (rate samples), not as a growing total.
 */
export function cumulativeToRatePerSec(pts: DataPoint[]): DataPoint[] {
  if (pts.length === 0) {
    return [];
  }
  const sorted = [...pts].sort((a, b) => a.timestamp_nanos - b.timestamp_nanos);
  const out: DataPoint[] = [];
  for (let i = 0; i < sorted.length; i++) {
    if (i === 0) {
      out.push({ timestamp_nanos: sorted[0].timestamp_nanos, value: 0 });
      continue;
    }
    const dtSec = (sorted[i].timestamp_nanos - sorted[i - 1].timestamp_nanos) / 1_000_000_000;
    const delta = Math.max(0, sorted[i].value - sorted[i - 1].value);
    const rate = dtSec > 0 ? delta / dtSec : 0;
    out.push({ timestamp_nanos: sorted[i].timestamp_nanos, value: rate });
  }
  return out;
}

function sortedPoints(byTs: Map<number, MetricsChartPoint>): MetricsChartPoint[] {
  return Array.from(byTs.entries())
    .sort((a, b) => a[0] - b[0])
    .map(([, v]) => v);
}

export interface SysbenchCharts {
  throughput: MetricsChartPoint[];
  latency: MetricsChartPoint[];
  summary: MetricsChartPoint[];
}

export function buildSysbenchCharts(
  results: TsResult[],
  formatChartTime: (ms: number) => string,
): SysbenchCharts {
  const throughput = new Map<number, MetricsChartPoint>();
  const latency = new Map<number, MetricsChartPoint>();

  for (const tt of SB_TX_TYPES) {
    mergeSeries(throughput, findPoints(results, jdbcTxCount(tt)), tt, formatChartTime);
    mergeSeries(latency, findPoints(results, jdbcTxLatency(tt)), tt, formatChartTime);
  }

  return {
    throughput: sortedPoints(throughput),
    latency: sortedPoints(latency),
    summary: buildDriverTpsErrorsSummary(results, formatChartTime),
  };
}

/** TPS + Errors/s for the pinned monitor chart (works for TPC-C / Sysbench / TSBS). */
export function buildDriverTpsErrorsSummary(
  results: TsResult[],
  formatChartTime: (ms: number) => string,
): MetricsChartPoint[] {
  const summary = new Map<number, MetricsChartPoint>();
  mergeSeries(summary, findPoints(results, JDBC_TPS), "tps", formatChartTime);
  mergeSeries(
    summary,
    cumulativeToRatePerSec(findPoints(results, JDBC_ERRORS)),
    "errors",
    formatChartTime,
  );
  return sortedPoints(summary);
}
