import React from "react";
import { Line } from "recharts";
import { ExperimentCurrent, StatusSnapshot } from "../api";
import MetricLineChart from "../components/MetricLineChart";
import {
  TSBS_ACCENT,
} from "../metrics/tsbsConstants";
import { ChartTimeWindow, MetricsChartPoint } from "../metrics/chartTypes";

interface TsbsPageProps {
  snap: StatusSnapshot;
  throughputData: MetricsChartPoint[];
  cumulativeData: MetricsChartPoint[];
  workersData: MetricsChartPoint[];
  active: boolean;
  blockedBy?: string | null;
  experiment?: ExperimentCurrent | null;
  timeWindow?: ChartTimeWindow;
  formatXTick?: (ms: number) => string;
  /** Hide idle/blocked banners (unified monitor page). */
  compact?: boolean;
}

export default function TsbsPage({
  snap,
  throughputData,
  cumulativeData,
  workersData,
  active,
  blockedBy,
  experiment,
  timeWindow,
  formatXTick,
  compact = false,
}: TsbsPageProps) {
  const showMetrics = !blockedBy;
  const message = snap.tsbs_message?.trim();

  const hasChartData =
    throughputData.length > 0 || cumulativeData.length > 0 || workersData.length > 0;

  return (
    <>
      {!compact && blockedBy && (
        <div className="info-banner">
          当前正在运行 {blockedBy}，TSBS 指标不可用。
        </div>
      )}

      {!compact && !blockedBy && !active && experiment?.phase !== "PREPARING" && (
        <div className="info-banner">
          当前未运行 TSBS 发压。摘要与初始加载见右侧栏。
        </div>
      )}

      {!compact && message && showMetrics && (
        <div className="info-banner tsbs-status-banner">
          <strong>TSBS</strong> {message}
        </div>
      )}

      {showMetrics && (
        <>
          {!compact && !hasChartData && active && (
            <div className="info-banner">
              正在采集 TSBS 时序指标，请稍候…
            </div>
          )}

          <div className="charts">
            <div className="chart-panel">
              <h2>写入吞吐</h2>
              <MetricLineChart data={throughputData} timeWindow={timeWindow} formatXTick={formatXTick}>
                <Line
                  type="monotone"
                  dataKey="rowsPerSec"
                  name="Rows/s"
                  stroke={TSBS_ACCENT.rowsPerSec}
                  dot={false}
                  strokeWidth={2}
                />
                <Line
                  type="monotone"
                  dataKey="metricsPerSec"
                  name="Metrics/s"
                  stroke={TSBS_ACCENT.metricsPerSec}
                  dot={false}
                  strokeWidth={2}
                />
              </MetricLineChart>
            </div>
            <div className="chart-panel">
              <h2>累计写入</h2>
              <MetricLineChart data={cumulativeData} timeWindow={timeWindow} formatXTick={formatXTick}>
                <Line
                  type="monotone"
                  dataKey="rowsTotal"
                  name="Rows"
                  stroke={TSBS_ACCENT.rowsTotal}
                  dot={false}
                  strokeWidth={2}
                />
                <Line
                  type="monotone"
                  dataKey="metricsTotal"
                  name="Metrics"
                  stroke={TSBS_ACCENT.metricsPerSec}
                  dot={false}
                  strokeWidth={2}
                />
              </MetricLineChart>
            </div>
            <div className="chart-panel">
              <h2>Workers</h2>
              <MetricLineChart data={workersData} timeWindow={timeWindow} formatXTick={formatXTick}>
                <Line
                  type="monotone"
                  dataKey="workers"
                  name="Workers"
                  stroke={TSBS_ACCENT.workers}
                  dot={false}
                  strokeWidth={2}
                />
              </MetricLineChart>
            </div>
          </div>
        </>
      )}
    </>
  );
}
