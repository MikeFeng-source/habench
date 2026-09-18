import React, { useMemo, useRef } from "react";
import {
  CartesianGrid,
  Legend,
  Line,
  LineChart,
  ReferenceLine,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { ExperimentMarker } from "../api";
import {
  CHART_AXIS_LINE,
  CHART_AXIS_TICK,
  CHART_CURSOR,
  CHART_GRID,
  CHART_TOOLTIP_STYLE,
} from "./MetricLineChart";
import { formatMetricFixed1 } from "../metrics/formatMetric";
import { niceYMax } from "../metrics/yAxisDomain";

export interface TpsChartPoint {
  ts: number;
  tps: number;
}

/** @deprecated use TpsChartPoint */
export type TpmChartPoint = TpsChartPoint;

const MARKER_COLORS: Record<string, string> = {
  inject: "#ea4335",
  degraded: "#f9ab00",
  recover: "#ea4335",
  phase: "#7eb8ff",
};

const FAULT_MARKER_KINDS = new Set(["inject", "recover"]);

const CHART_MARGINS = { top: 48, right: 24, left: 4, bottom: 12 };
const CHART_HEIGHT = 480;

const SHORT_LABELS: Record<string, string> = {
  故障注入: "注入",
  业务跌落: "跌落",
  业务恢复: "恢复",
  已创建: "已创建",
  CREATED: "已创建",
  准备: "准备",
  准备中: "准备",
  PREPARING: "准备",
  预热: "预热",
  WARMING_UP: "预热",
  稳态基线: "稳态",
  STEADY: "稳态",
  恢复后稳态: "恢复后稳态",
  STEADY_POST: "恢复后稳态",
  一致性验证: "验证",
  VERIFYING: "验证",
  完成: "完成",
  已完成: "完成",
  COMPLETED: "完成",
  失败: "失败",
  FAILED: "失败",
  已中断: "中断",
  INTERRUPTED: "中断",
};

interface ExperimentTimelineChartProps {
  data: TpsChartPoint[];
  markers: ExperimentMarker[];
  formatTime: (ms: number) => string;
  /** Experiment time window — keep X axis aligned even if TPS ring buffer trims early points. */
  timeWindow: { startMs: number; endMs: number };
}

interface MarkerLabelProps {
  viewBox?: { x?: number; y?: number };
  value?: string;
  fill?: string;
  lane?: number;
}

function MarkerEventLabel({ viewBox, value, fill, lane = 0 }: MarkerLabelProps) {
  const x = viewBox?.x ?? 0;
  const y = viewBox?.y ?? 0;
  const dy = 14 + lane * 16;
  return (
    <text
      x={x + 5}
      y={y + dy}
      fill={fill ?? "#9aa0a6"}
      fontSize={10}
      textAnchor="start"
      className="experiment-marker-label"
    >
      {value}
    </text>
  );
}

export default function ExperimentTimelineChart({
  data,
  markers,
  formatTime,
  timeWindow,
}: ExperimentTimelineChartProps) {
  let faultLane = 0;
  let phaseLane = 0;
  const stickyYMax = useRef(10);
  const yAxisMax = useMemo(() => {
    const maxTps = data.length === 0 ? 0 : Math.max(...data.map((point) => point.tps));
    const current = niceYMax(maxTps, 10);
    stickyYMax.current = Math.max(stickyYMax.current, current);
    return stickyYMax.current;
  }, [data]);
  const xDomain = useMemo(
    (): [number, number] => [timeWindow.startMs, timeWindow.endMs],
    [timeWindow.startMs, timeWindow.endMs],
  );

  return (
    <div className="linegraph experiment-timeline-chart">
      <ResponsiveContainer width="100%" height={CHART_HEIGHT}>
        <LineChart data={data} margin={CHART_MARGINS}>
          <CartesianGrid {...CHART_GRID} />
          <XAxis
            dataKey="ts"
            type="number"
            domain={xDomain}
            allowDataOverflow
            tickFormatter={(ts) => formatTime(Number(ts))}
            tick={CHART_AXIS_TICK}
            axisLine={CHART_AXIS_LINE}
            tickLine={CHART_AXIS_LINE}
            minTickGap={56}
            interval="preserveStartEnd"
          />
          <YAxis
            tick={CHART_AXIS_TICK}
            axisLine={CHART_AXIS_LINE}
            tickLine={CHART_AXIS_LINE}
            width={64}
            domain={[0, yAxisMax]}
            allowDataOverflow
            allowDecimals
            tickFormatter={(value) => formatMetricFixed1(Number(value))}
            label={{
              value: "TPS",
              angle: -90,
              position: "insideLeft",
              offset: 12,
              style: { fill: CHART_AXIS_TICK.fill, fontSize: 12 },
            }}
          />
          <Tooltip
            contentStyle={CHART_TOOLTIP_STYLE}
            cursor={CHART_CURSOR}
            labelFormatter={(ts) => formatTime(Number(ts))}
            formatter={(value: number) => [formatMetricFixed1(value), "TPS"]}
          />
          <Legend
            verticalAlign="bottom"
            wrapperStyle={{ paddingTop: 8, fontSize: 12 }}
          />
          {markers.map((m, i) => {
            const isPhase = m.kind === "phase";
            const lane = isPhase ? phaseLane++ % 5 : faultLane++ % 4;
            const isFaultMarker = FAULT_MARKER_KINDS.has(m.kind);
            const stroke = MARKER_COLORS[m.kind] ?? "#9aa0a6";
            const labelText = SHORT_LABELS[m.label] ?? m.label;
            return (
            <ReferenceLine
              key={`${m.kind}-${m.ts}-${i}`}
              x={m.ts}
              stroke={stroke}
              strokeDasharray={isPhase || isFaultMarker ? "6 4" : undefined}
              strokeWidth={isPhase ? 1 : 2}
              ifOverflow="hidden"
              label={
                <MarkerEventLabel
                  value={labelText}
                  fill={stroke}
                  lane={lane}
                />
              }
            />
            );
          })}
          <Line
            type="monotone"
            dataKey="tps"
            name="TPS"
            stroke="#34a853"
            dot={false}
            strokeWidth={2}
            isAnimationActive={false}
          />
        </LineChart>
      </ResponsiveContainer>
    </div>
  );
}
