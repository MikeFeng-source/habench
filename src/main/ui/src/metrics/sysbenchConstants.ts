export const SB_TX_TYPES = [
  "point_select",
  "simple_range",
  "sum_range",
  "order_range",
  "distinct_range",
  "index_update",
  "non_index_update",
  "delete",
  "insert",
] as const;

export const SB_TX_LABELS: Record<string, string> = {
  point_select: "Point Select",
  simple_range: "Simple Range",
  sum_range: "Sum Range",
  order_range: "Order Range",
  distinct_range: "Distinct Range",
  index_update: "Index Update",
  non_index_update: "Non-Index Update",
  delete: "Delete",
  insert: "Insert",
};

import { colorMapForKeys, UI_COLORS } from "../theme/chartTheme";

export const SB_TX_COLORS: Record<string, string> = colorMapForKeys(SB_TX_TYPES);

export const SYSBENCH_ACCENT = {
  tps: UI_COLORS.healthy,
  errors: UI_COLORS.alert,
} as const;

export const JDBC_TPS = "jdbc.driver.tps";
export const JDBC_ERRORS = "jdbc.driver.tx.errors";

export function jdbcTxCount(type: string): string {
  return `jdbc.driver.tx.count.${type}`;
}

export function jdbcTxLatency(type: string): string {
  return `jdbc.driver.tx.latency.ewma.${type}`;
}

export function buildSysbenchTsQueries(): { name: string; aggregation?: "avg" | "last" }[] {
  return [
    ...buildDriverTpsErrorsTsQueries(),
    ...SB_TX_TYPES.map((tt) => ({ name: jdbcTxCount(tt), aggregation: "last" as const })),
    ...SB_TX_TYPES.map((tt) => ({ name: jdbcTxLatency(tt) })),
  ];
}

/** Primary TPS / Errors series — shared by all JDBC drivers on the monitor page. */
export function buildDriverTpsErrorsTsQueries(): { name: string; aggregation?: "avg" | "last" }[] {
  return [
    { name: JDBC_TPS },
    { name: JDBC_ERRORS, aggregation: "last" },
  ];
}

export function isSysbenchMode(mode?: string): boolean {
  return mode === "SYSBENCH" || mode === "sysbench";
}
