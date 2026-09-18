import React, { Suspense, lazy } from "react";
import { isTsbsMode } from "../metrics/tsbsConstants";
import { MetricsChartPoint } from "../metrics/chartTypes";

const DriverSqlOverview = lazy(() => import("../components/DriverSqlOverview"));

interface ClusterMetricsPageProps {
  driverSqlThroughput: MetricsChartPoint[];
  driverSqlLatency: MetricsChartPoint[];
  driverSqlByteTraffic: MetricsChartPoint[];
  mode?: string;
}

function hasSqlThroughput(data: MetricsChartPoint[]): boolean {
  return data.some(
    (p) =>
      Number(p.select ?? 0) > 0
      || Number(p.insert ?? 0) > 0
      || Number(p.update ?? 0) > 0
      || Number(p.delete ?? 0) > 0,
  );
}

export default function ClusterMetricsPage({
  driverSqlThroughput,
  driverSqlLatency,
  driverSqlByteTraffic,
  mode,
}: ClusterMetricsPageProps) {
  const hasDriverData =
    hasSqlThroughput(driverSqlThroughput)
    || driverSqlLatency.length > 0
    || driverSqlByteTraffic.some(
      (p) => Number(p.bytesIn ?? 0) > 0 || Number(p.bytesOut ?? 0) > 0,
    );

  return (
    <>
      {!hasDriverData && !isTsbsMode(mode) && (
        <div className="info-banner">
          暂无发压端 SQL 指标。请通过「实验配置」启动 TPC-C / Sysbench / TSBS 发压。
        </div>
      )}
      <Suspense fallback={<div className="info-banner">加载图表…</div>}>
        <DriverSqlOverview
          sqlThroughput={driverSqlThroughput}
          sqlLatency={driverSqlLatency}
          sqlByteTraffic={driverSqlByteTraffic}
        />
      </Suspense>
    </>
  );
}
