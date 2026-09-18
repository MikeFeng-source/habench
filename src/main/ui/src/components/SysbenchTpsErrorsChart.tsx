import React from "react";
import { Line } from "recharts";
import MetricLineChart from "./MetricLineChart";
import Visualization from "./Visualization";
import { formatMetricFixed1 } from "../metrics/formatMetric";
import { ChartTimeWindow, MetricsChartPoint } from "../metrics/chartTypes";

interface SysbenchTpsErrorsChartProps {
  data: MetricsChartPoint[];
  timeWindow?: ChartTimeWindow;
  formatXTick?: (ms: number) => string;
}

/** Primary Sysbench rate chart — shown at top of monitor page. */
export default function SysbenchTpsErrorsChart({
  data,
  timeWindow,
  formatXTick,
}: SysbenchTpsErrorsChartProps) {
  return (
    <div className="chart-group monitor-primary-charts">
      <Visualization
        title="TPS & Errors/s"
        subtitle="ops / s"
        tooltip="发压端事务吞吐与错误速率（每秒）。各驱动均写入 jdbc.driver.tps；无发压时仍按时间范围展示历史曲线。"
      >
        <MetricLineChart
          data={data}
          yAxisLabel="ops / s"
          timeWindow={timeWindow}
          formatXTick={formatXTick}
          stickyYMax={false}
          tooltipFormatter={(value, name) =>
            name && String(name).toLowerCase().includes("error")
              ? `${formatMetricFixed1(Number(value))} /s`
              : formatMetricFixed1(Number(value))
          }
        >
          <Line type="monotone" dataKey="tps" name="TPS" stroke="#37a806" dot={false} strokeWidth={2} />
          <Line
            type="monotone"
            dataKey="errors"
            name="Errors/s"
            stroke="#ff3b4e"
            dot={false}
            strokeWidth={2}
          />
        </MetricLineChart>
      </Visualization>
    </div>
  );
}
