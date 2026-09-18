/** Round to at most one decimal place. */
export function roundMetric(value: number): number {
  if (!Number.isFinite(value)) {
    return 0;
  }
  return Math.round(value * 10) / 10;
}

/** Display metric with at most one decimal (trailing .0 omitted for integers). */
export function formatMetric(value: number | null | undefined): string {
  if (value == null || !Number.isFinite(value)) {
    return "0";
  }
  const rounded = roundMetric(value);
  if (Number.isInteger(rounded)) {
    return String(rounded);
  }
  return rounded.toFixed(1);
}

/** Always show exactly one decimal place (charts / rates). */
export function formatMetricFixed1(value: number | null | undefined): string {
  if (value == null || !Number.isFinite(value)) {
    return "0.0";
  }
  return roundMetric(value).toFixed(1);
}
