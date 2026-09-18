import React, { ReactNode, useMemo, useRef } from "react";
import {
  CartesianGrid,
  Legend,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { UI_COLORS } from "../theme/chartTheme";
import type { ChartTimeWindow } from "../metrics/chartTypes";
import { formatMetric } from "../metrics/formatMetric";
import { maxNumericForKeys, maxNumericInRows, niceYMax } from "../metrics/yAxisDomain";

export const CHART_MARGINS = { top: 20, right: 15, bottom: 0, left: 15 };

export const CHART_GRID = {
  strokeDasharray: "3 3",
  horizontal: true,
  vertical: true,
  stroke: UI_COLORS.chartGrid,
};

export const CHART_AXIS_TICK = { fontSize: 12, fill: UI_COLORS.chartTick };
export const CHART_AXIS_LINE = { stroke: UI_COLORS.chartAxis };
export const CHART_TOOLTIP_STYLE = {
  background: UI_COLORS.surface,
  border: `1px solid ${UI_COLORS.borderLight}`,
  borderRadius: 4,
  boxShadow: "0 2px 8px rgba(0, 0, 0, 0.12)",
  fontSize: 12,
  color: UI_COLORS.text,
};
export const CHART_CURSOR = {
  stroke: UI_COLORS.chartCursor,
  strokeDasharray: "3 3",
};

interface MetricLineChartProps {
  data: object[];
  height?: number;
  children: ReactNode;
  yTickFormatter?: (value: number) => string;
  tooltipFormatter?: (value: number, name?: string) => string;
  yAxisLabel?: string;
  /**
   * Series keys that use a right Y-axis (own scale). Left axis scales the remaining
   * numeric keys. Child {@code <Line>} for these keys should set {@code yAxisId="right"}.
   */
  rightDataKeys?: ReadonlyArray<string>;
  rightYAxisLabel?: string;
  rightYTickFormatter?: (value: number) => string;
  /** When true (default), Y max only grows during this chart mount — avoids jitter. */
  stickyYMax?: boolean;
  /** Reset sticky ceiling when this key changes (e.g. experiment id). */
  yScaleKey?: string;
  /**
   * When set, X axis uses numeric {@code ts} and a fixed lookback domain so changing
   * the time-range control zooms the window (instead of stretching sparse points).
   */
  timeWindow?: ChartTimeWindow;
  formatXTick?: (ms: number) => string;
}

export default function MetricLineChart({
  data,
  height = 200,
  children,
  yTickFormatter,
  tooltipFormatter,
  yAxisLabel,
  rightDataKeys,
  rightYAxisLabel,
  rightYTickFormatter,
  stickyYMax = true,
  yScaleKey = "",
  timeWindow,
  formatXTick,
}: MetricLineChartProps) {
  const formatTick = yTickFormatter ?? ((v: number) => formatMetric(v));
  const formatRightTick = rightYTickFormatter ?? formatTick;
  const dualAxis = Boolean(rightDataKeys && rightDataKeys.length > 0);

  const stickyLeftRef = useRef(0);
  const stickyRightRef = useRef(0);
  const keyRef = useRef(yScaleKey);
  if (keyRef.current !== yScaleKey) {
    keyRef.current = yScaleKey;
    stickyLeftRef.current = 0;
    stickyRightRef.current = 0;
  }

  const { leftMax, rightMax } = useMemo(() => {
    let leftRaw: number;
    let rightRaw = 0;
    if (dualAxis && rightDataKeys) {
      const skipRight = new Set<string>(["t", "ts", ...rightDataKeys]);
      leftRaw = maxNumericInRows(data, skipRight);
      rightRaw = maxNumericForKeys(data, rightDataKeys);
    } else {
      leftRaw = maxNumericInRows(data);
    }
    const left = niceYMax(leftRaw);
    const right = niceYMax(rightRaw, 1);
    if (!stickyYMax) {
      return { leftMax: left, rightMax: right };
    }
    stickyLeftRef.current = Math.max(stickyLeftRef.current, left);
    stickyRightRef.current = Math.max(stickyRightRef.current, right);
    return {
      leftMax: stickyLeftRef.current,
      rightMax: stickyRightRef.current,
    };
  }, [data, stickyYMax, dualAxis, rightDataKeys]);

  const margins = dualAxis
    ? { ...CHART_MARGINS, right: 48 }
    : CHART_MARGINS;

  return (
    <div className="linegraph">
      <ResponsiveContainer width="100%" height={height}>
        <LineChart data={data} margin={margins}>
          <CartesianGrid {...CHART_GRID} />
          <XAxis
            dataKey={timeWindow ? "ts" : "t"}
            type={timeWindow ? "number" : "category"}
            domain={
              timeWindow
                ? [timeWindow.startMs, timeWindow.endMs]
                : undefined
            }
            tick={CHART_AXIS_TICK}
            axisLine={CHART_AXIS_LINE}
            tickLine={CHART_AXIS_LINE}
            minTickGap={40}
            tickFormatter={
              timeWindow
                ? (v) =>
                    formatXTick
                      ? formatXTick(Number(v))
                      : new Date(Number(v)).toLocaleTimeString()
                : undefined
            }
            allowDataOverflow={Boolean(timeWindow)}
          />
          <YAxis
            yAxisId={dualAxis ? "left" : undefined}
            tick={CHART_AXIS_TICK}
            axisLine={CHART_AXIS_LINE}
            tickLine={CHART_AXIS_LINE}
            tickFormatter={(v) => formatTick(Number(v))}
            domain={[0, leftMax]}
            allowDataOverflow
            label={
              yAxisLabel
                ? {
                    value: yAxisLabel,
                    angle: -90,
                    position: "insideLeft",
                    offset: 10,
                    style: { fontSize: 12, fill: UI_COLORS.chartTick },
                  }
                : undefined
            }
          />
          {dualAxis && (
            <YAxis
              yAxisId="right"
              orientation="right"
              tick={{ ...CHART_AXIS_TICK, fill: UI_COLORS.alert }}
              axisLine={{ stroke: UI_COLORS.alert }}
              tickLine={{ stroke: UI_COLORS.alert }}
              tickFormatter={(v) => formatRightTick(Number(v))}
              domain={[0, rightMax]}
              allowDataOverflow
              width={48}
              label={
                rightYAxisLabel
                  ? {
                      value: rightYAxisLabel,
                      angle: 90,
                      position: "insideRight",
                      offset: 4,
                      style: { fontSize: 12, fill: UI_COLORS.alert },
                    }
                  : undefined
              }
            />
          )}
          <Tooltip
            contentStyle={CHART_TOOLTIP_STYLE}
            cursor={CHART_CURSOR}
            formatter={(value: number, name: string) => {
              const formatted = tooltipFormatter
                ? tooltipFormatter(value, name)
                : formatTick(value);
              return [formatted, name];
            }}
          />
          <Legend
            wrapperStyle={{ fontSize: 12, color: UI_COLORS.chartTick }}
            formatter={(value) => (
              <span style={{ color: UI_COLORS.chartTick, marginLeft: 8 }}>{value}</span>
            )}
          />
          {children}
        </LineChart>
      </ResponsiveContainer>
    </div>
  );
}
