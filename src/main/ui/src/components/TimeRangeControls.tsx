import React from "react";

export type TimeUnit = "minute" | "hour" | "day";

export interface TimeRange {
  value: number;
  unit: TimeUnit;
}

/** Fixed lookback window presets (short labels for the toolbar). */
export const TIME_PRESETS: { range: TimeRange; label: string; shortLabel: string }[] = [
  { range: { value: 1, unit: "minute" }, label: "过去 1 分钟", shortLabel: "1 分钟" },
  { range: { value: 5, unit: "minute" }, label: "过去 5 分钟", shortLabel: "5 分钟" },
  { range: { value: 10, unit: "minute" }, label: "过去 10 分钟", shortLabel: "10 分钟" },
  { range: { value: 30, unit: "minute" }, label: "过去 30 分钟", shortLabel: "30 分钟" },
  { range: { value: 1, unit: "hour" }, label: "过去 1 小时", shortLabel: "1 小时" },
  { range: { value: 6, unit: "hour" }, label: "过去 6 小时", shortLabel: "6 小时" },
  { range: { value: 1, unit: "day" }, label: "过去 1 天", shortLabel: "1 天" },
];

export const DEFAULT_TIME_RANGE: TimeRange = { ...TIME_PRESETS[2].range };

/** Default 10s sampling for SQL / driver overview */
export const DEFAULT_SAMPLE_NANOS = 10_000_000_000;

const MS_PER_UNIT: Record<TimeUnit, number> = {
  minute: 60_000,
  hour: 3_600_000,
  day: 86_400_000,
};

export function rangeToMs(range: TimeRange): number {
  return range.value * MS_PER_UNIT[range.unit];
}

export function rangeKey(range: TimeRange): string {
  return `${range.value}-${range.unit}`;
}

export function computeSampleNanos(rangeMs: number): number {
  const targetPoints = 120;
  const rangeNanos = rangeMs * 1_000_000;
  const bucket = DEFAULT_SAMPLE_NANOS;
  return Math.max(bucket, Math.ceil(rangeNanos / targetPoints / bucket) * bucket);
}

export function formatTime(ms: number, rangeMs: number): string {
  if (rangeMs >= MS_PER_UNIT.day) {
    return new Date(ms).toLocaleString(undefined, {
      month: "short",
      day: "numeric",
      hour: "2-digit",
      minute: "2-digit",
    });
  }
  if (rangeMs >= 6 * MS_PER_UNIT.hour) {
    return new Date(ms).toLocaleString(undefined, {
      hour: "2-digit",
      minute: "2-digit",
    });
  }
  if (rangeMs <= 5 * MS_PER_UNIT.minute) {
    return new Date(ms).toLocaleTimeString(undefined, {
      hour: "2-digit",
      minute: "2-digit",
      second: "2-digit",
    });
  }
  return new Date(ms).toLocaleTimeString(undefined, {
    hour: "2-digit",
    minute: "2-digit",
  });
}

interface TimeRangeControlsProps {
  timeRange: TimeRange;
  onChange: (range: TimeRange) => void;
  className?: string;
}

export default function TimeRangeControls({
  timeRange,
  onChange,
  className = "header-controls",
}: TimeRangeControlsProps) {
  const selectedKey = rangeKey(timeRange);

  return (
    <div className={className}>
      <div className="time-range-select-wrap time-range-pills-wrap" role="group" aria-label="时间范围">
        <span className="time-range-select-label">时间范围</span>
        <div className="time-range-pills">
          {TIME_PRESETS.map(({ range, label, shortLabel }) => {
            const key = rangeKey(range);
            const active = key === selectedKey;
            return (
              <button
                key={key}
                type="button"
                className={`time-range-pill${active ? " active" : ""}`}
                title={label}
                aria-pressed={active}
                onClick={() => onChange({ value: range.value, unit: range.unit })}
              >
                {shortLabel}
              </button>
            );
          })}
        </div>
      </div>
    </div>
  );
}
