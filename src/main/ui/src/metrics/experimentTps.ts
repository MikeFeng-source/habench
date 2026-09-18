import { ExperimentCurrent } from "../api";
import { TpsChartPoint } from "../components/ExperimentTimelineChart";
import { roundMetric } from "./formatMetric";
import { isSysbenchMode } from "./sysbenchConstants";
import { isTsbsMode } from "./tsbsConstants";
import { isTpccMode } from "./driverStatus";

type DataPoint = { timestamp_nanos: number; value: number };

type TsResult = {
  query: { name: string };
  datapoints: DataPoint[];
};

function findPoints(results: TsResult[], name: string): DataPoint[] {
  return results.find((r) => r.query.name === name)?.datapoints ?? [];
}

/** Metric names to query for experiment TPS chart (TPS preferred; TPM legacy ÷60). */
export function experimentTpsMetricNames(
  experiment?: ExperimentCurrent | null,
  snapMode?: string,
): string[] {
  const dt = (experiment?.driver_type ?? "").toLowerCase();
  if (dt === "sysbench") {
    return ["jdbc.driver.tps", "jdbc.driver.tpm"];
  }
  if (dt === "tsbs") {
    return ["bmsql.tsbs.rows.per_sec"];
  }
  if (dt === "tpcc") {
    return ["bmsql.driver.tps", "bmsql.driver.tpm"];
  }
  if (isSysbenchMode(snapMode)) {
    return ["jdbc.driver.tps", "jdbc.driver.tpm"];
  }
  if (isTsbsMode(snapMode)) {
    return ["bmsql.tsbs.rows.per_sec"];
  }
  if (isTpccMode(snapMode)) {
    return ["bmsql.driver.tps", "bmsql.driver.tpm"];
  }
  return [
    "jdbc.driver.tps",
    "bmsql.driver.tps",
    "bmsql.tsbs.rows.per_sec",
    "jdbc.driver.tpm",
    "bmsql.driver.tpm",
  ];
}

function normalizeTps(metricName: string, value: number): number {
  const tps = metricName.endsWith(".tpm") ? value / 60.0 : value;
  return roundMetric(tps);
}

export function collectExperimentTpsPoints(
  results: TsResult[],
  metricNames: string[],
): TpsChartPoint[] {
  const byTs = new Map<number, number>();
  for (const name of metricNames) {
    for (const p of findPoints(results, name)) {
      const ts = Math.floor(p.timestamp_nanos / 1_000_000);
      const tps = normalizeTps(name, p.value);
      const prev = byTs.get(ts);
      if (prev == null || name.endsWith(".tps")) {
        byTs.set(ts, tps);
      }
    }
  }
  return Array.from(byTs.entries())
    .sort((a, b) => a[0] - b[0])
    .map(([ts, tps]) => ({ ts, tps }));
}
