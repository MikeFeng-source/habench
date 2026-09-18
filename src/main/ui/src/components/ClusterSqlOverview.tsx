import React from "react";
import { Line } from "recharts";
import MetricLineChart from "./MetricLineChart";
import Visualization from "./Visualization";
import { CLUSTER_SQL_COLORS, CLUSTER_SQL_LABELS, CLUSTER_SQL_METRICS } from "../metrics/clusterSqlConstants";
import { MetricsChartPoint } from "../metrics/chartTypes";

import { formatMetricFixed1 } from "../metrics/formatMetric";

const fmtSqlRate = (v: number) => formatMetricFixed1(v);
const fmtMs = (v: number) => `${formatMetricFixed1(v)} ms`;

interface ClusterSqlOverviewProps {
  sqlThroughput: MetricsChartPoint[];
  sqlLatency: MetricsChartPoint[];
  error?: string | null;
}

export default function ClusterSqlOverview({
  sqlThroughput,
  sqlLatency,
  error,
}: ClusterSqlOverviewProps) {
  return (
    <div className="cluster-sql-section">
      {error && <div className="error-banner cluster-sql-error">{error}</div>}
      <div className="chart-group cluster-sql-charts">
        <Visualization
          title="SQL"
          subtitle="count / 10s"
          tooltip="每十秒执行的 SELECT、INSERT、UPDATE、DELETE 平均值（集群汇总）"
        >
          <MetricLineChart
            data={sqlThroughput}
            yTickFormatter={fmtSqlRate}
            tooltipFormatter={fmtSqlRate}
          >
            <Line
              type="monotone"
              dataKey="select"
              name={CLUSTER_SQL_LABELS[CLUSTER_SQL_METRICS.select]}
              stroke={CLUSTER_SQL_COLORS[CLUSTER_SQL_METRICS.select]}
              dot={false}
              strokeWidth={2}
            />
            <Line
              type="monotone"
              dataKey="insert"
              name={CLUSTER_SQL_LABELS[CLUSTER_SQL_METRICS.insert]}
              stroke={CLUSTER_SQL_COLORS[CLUSTER_SQL_METRICS.insert]}
              dot={false}
              strokeWidth={2}
            />
            <Line
              type="monotone"
              dataKey="update"
              name={CLUSTER_SQL_LABELS[CLUSTER_SQL_METRICS.update]}
              stroke={CLUSTER_SQL_COLORS[CLUSTER_SQL_METRICS.update]}
              dot={false}
              strokeWidth={2}
            />
            <Line
              type="monotone"
              dataKey="delete"
              name={CLUSTER_SQL_LABELS[CLUSTER_SQL_METRICS.delete]}
              stroke={CLUSTER_SQL_COLORS[CLUSTER_SQL_METRICS.delete]}
              dot={false}
              strokeWidth={2}
            />
          </MetricLineChart>
        </Visualization>

        <Visualization
          title="服务延迟：SQL P99"
          subtitle="ms"
          tooltip="过去一分钟 SQL 服务延迟 P99（不含客户端网络延迟）"
        >
          <MetricLineChart
            data={sqlLatency}
            yTickFormatter={fmtMs}
            tooltipFormatter={fmtMs}
            yAxisLabel="ms"
          >
            <Line
              type="monotone"
              dataKey="p99"
              name="P99"
              stroke={CLUSTER_SQL_COLORS[CLUSTER_SQL_METRICS.latencyP99]}
              dot={false}
              strokeWidth={2}
            />
          </MetricLineChart>
        </Visualization>
      </div>
    </div>
  );
}
