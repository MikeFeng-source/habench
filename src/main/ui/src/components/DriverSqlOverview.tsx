import React from "react";
import { Line } from "recharts";
import MetricLineChart from "./MetricLineChart";
import Visualization from "./Visualization";
import {
  DRIVER_SQL_COLORS,
  DRIVER_SQL_LABELS,
  DRIVER_SQL_METRICS,
} from "../metrics/driverSqlConstants";
import { ChartTimeWindow, MetricsChartPoint } from "../metrics/chartTypes";

import { formatMetricFixed1 } from "../metrics/formatMetric";

const fmtQueries = (v: number) => formatMetricFixed1(v);
const fmtMs = (v: number) => `${formatMetricFixed1(v)} ms`;

function fmtBytesPerSec(v: number): string {
  const abs = Math.abs(v);
  if (abs >= 1024 * 1024) {
    return `${formatMetricFixed1(v / 1024 / 1024)} MiB/s`;
  }
  if (abs >= 1024) {
    return `${formatMetricFixed1(v / 1024)} KiB/s`;
  }
  return `${formatMetricFixed1(v)} B/s`;
}

interface DriverSqlOverviewProps {
  sqlThroughput: MetricsChartPoint[];
  sqlLatency: MetricsChartPoint[];
  sqlByteTraffic: MetricsChartPoint[];
  timeWindow?: ChartTimeWindow;
  formatXTick?: (ms: number) => string;
}

export default function DriverSqlOverview({
  sqlThroughput,
  sqlLatency,
  sqlByteTraffic,
  timeWindow,
  formatXTick,
}: DriverSqlOverviewProps) {
  return (
    <div className="cluster-sql-section">
      <div className="chart-group cluster-sql-charts">
        <Visualization
          title="SQL"
          subtitle="ops / s"
          tooltip="发压端 JDBC 成功执行速率（次/秒）。按实际 flush 间隔计算，与上方 TPS 同单位。insert-only 时 INSERT ≈ TPS；混合 OLTP 时各语句之和通常大于 TPS（一笔事务多条 SQL）。"
        >
          <MetricLineChart
            data={sqlThroughput}
            yTickFormatter={fmtQueries}
            tooltipFormatter={fmtQueries}
            yAxisLabel="ops / s"
            timeWindow={timeWindow}
            formatXTick={formatXTick}
            stickyYMax={false}
          >
            <Line
              type="monotone"
              dataKey="select"
              name={DRIVER_SQL_LABELS[DRIVER_SQL_METRICS.select]}
              stroke={DRIVER_SQL_COLORS[DRIVER_SQL_METRICS.select]}
              dot={false}
              strokeWidth={2}
            />
            <Line
              type="monotone"
              dataKey="insert"
              name={DRIVER_SQL_LABELS[DRIVER_SQL_METRICS.insert]}
              stroke={DRIVER_SQL_COLORS[DRIVER_SQL_METRICS.insert]}
              dot={false}
              strokeWidth={2}
            />
            <Line
              type="monotone"
              dataKey="update"
              name={DRIVER_SQL_LABELS[DRIVER_SQL_METRICS.update]}
              stroke={DRIVER_SQL_COLORS[DRIVER_SQL_METRICS.update]}
              dot={false}
              strokeWidth={2}
            />
            <Line
              type="monotone"
              dataKey="delete"
              name={DRIVER_SQL_LABELS[DRIVER_SQL_METRICS.delete]}
              stroke={DRIVER_SQL_COLORS[DRIVER_SQL_METRICS.delete]}
              dot={false}
              strokeWidth={2}
            />
          </MetricLineChart>
        </Visualization>

        <Visualization
          title="SQL Byte Traffic"
          subtitle="bytes / s"
          tooltip="发压端估算的客户端网络流量速率（Bytes In≈SQL 文本，Bytes Out≈结果集读取），单位 B/s"
        >
          <MetricLineChart
            data={sqlByteTraffic}
            yTickFormatter={fmtBytesPerSec}
            tooltipFormatter={fmtBytesPerSec}
            yAxisLabel="byte traffic"
            timeWindow={timeWindow}
            formatXTick={formatXTick}
            stickyYMax={false}
          >
            <Line
              type="monotone"
              dataKey="bytesIn"
              name={DRIVER_SQL_LABELS[DRIVER_SQL_METRICS.bytesIn]}
              stroke={DRIVER_SQL_COLORS[DRIVER_SQL_METRICS.bytesIn]}
              dot={false}
              strokeWidth={2}
            />
            <Line
              type="monotone"
              dataKey="bytesOut"
              name={DRIVER_SQL_LABELS[DRIVER_SQL_METRICS.bytesOut]}
              stroke={DRIVER_SQL_COLORS[DRIVER_SQL_METRICS.bytesOut]}
              dot={false}
              strokeWidth={2}
            />
          </MetricLineChart>
        </Visualization>

        <Visualization
          title="客户端延迟：SQL Max"
          subtitle="ms"
          tooltip="采样窗口内发压端观测的 SQL 最大时延（毫秒，含 JDBC 与网络）"
        >
          <MetricLineChart
            data={sqlLatency}
            yTickFormatter={fmtMs}
            tooltipFormatter={fmtMs}
            yAxisLabel="ms"
            timeWindow={timeWindow}
            formatXTick={formatXTick}
            stickyYMax={false}
          >
            <Line
              type="monotone"
              dataKey="max"
              name="Max"
              stroke={DRIVER_SQL_COLORS[DRIVER_SQL_METRICS.latencyMax]}
              dot={false}
              strokeWidth={2}
            />
          </MetricLineChart>
        </Visualization>
      </div>
    </div>
  );
}
