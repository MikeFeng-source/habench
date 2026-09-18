/**
 * Shared UI / chart design tokens for habench.
 */
export const UI_COLORS = {
  background: "#F5F7FA",
  surface: "#ffffff",
  border: "rgba(0, 0, 0, 0.1)",
  borderLight: "#EDEDED",
  borderTable: "#dbe1ea",
  divider: "rgb(242, 242, 242)",

  heading: "#00294d",
  body: "#5F6C87",
  text: "#394455",
  secondary: "#7e89a9",
  tooltip: "#B8BBBC",

  link: "#3A7DE1",
  linkAlt: "#0788ff",
  healthy: "#37a806",
  healthyAlt: "#66AA26",
  warning: "#ffa53b",
  alert: "#ff3b4e",

  navActiveBg: "#F5F7FA",
  navActiveText: "#3A7DE1",

  chartGrid: "#e0e0e0",
  chartAxis: "#E5E7EB",
  chartTick: "#6B7280",
  chartCursor: "#E5E7EB",
} as const;

/** Chart series palette */
export const SERIES_PALETTE = [
  "#5F6C87",
  "#F2BE2C",
  "#F16969",
  "#4E9FD1",
  "#49D990",
  "#D77FBF",
  "#87326D",
  "#A3415B",
  "#B59153",
  "#C9DB6D",
  "#203D9B",
  "#748BF2",
  "#91C8F2",
  "#FF9696",
  "#EF843C",
  "#DCCD4B",
] as const;

export function seriesColor(index: number): string {
  return SERIES_PALETTE[index % SERIES_PALETTE.length];
}

export function colorMapForKeys(keys: readonly string[]): Record<string, string> {
  const map: Record<string, string> = {};
  keys.forEach((key, i) => {
    map[key] = seriesColor(i);
  });
  return map;
}
