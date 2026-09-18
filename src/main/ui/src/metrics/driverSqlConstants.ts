import { UI_COLORS } from "../theme/chartTheme";

/** Driver-side SQL metrics (JdbcStatementMetrics → TimeSeriesStore). */
export const DRIVER_SQL_METRICS = {
  select: "driver.sql.select.count",
  insert: "driver.sql.insert.count",
  update: "driver.sql.update.count",
  delete: "driver.sql.delete.count",
  latencyMax: "driver.sql.latency.max",
  bytesIn: "driver.sql.bytesin",
  bytesOut: "driver.sql.bytesout",
} as const;

export const DRIVER_SQL_LABELS: Record<string, string> = {
  [DRIVER_SQL_METRICS.select]: "SELECT",
  [DRIVER_SQL_METRICS.insert]: "INSERT",
  [DRIVER_SQL_METRICS.update]: "UPDATE",
  [DRIVER_SQL_METRICS.delete]: "DELETE",
  [DRIVER_SQL_METRICS.bytesIn]: "Bytes In",
  [DRIVER_SQL_METRICS.bytesOut]: "Bytes Out",
};

export const DRIVER_SQL_COLORS: Record<string, string> = {
  [DRIVER_SQL_METRICS.select]: UI_COLORS.linkAlt,
  [DRIVER_SQL_METRICS.insert]: UI_COLORS.healthy,
  [DRIVER_SQL_METRICS.update]: UI_COLORS.warning,
  [DRIVER_SQL_METRICS.delete]: UI_COLORS.alert,
  [DRIVER_SQL_METRICS.latencyMax]: UI_COLORS.linkAlt,
  [DRIVER_SQL_METRICS.bytesIn]: UI_COLORS.linkAlt,
  [DRIVER_SQL_METRICS.bytesOut]: UI_COLORS.healthy,
};

export function buildDriverSqlTsQueries(): { name: string }[] {
  return [
    { name: DRIVER_SQL_METRICS.select },
    { name: DRIVER_SQL_METRICS.insert },
    { name: DRIVER_SQL_METRICS.update },
    { name: DRIVER_SQL_METRICS.delete },
    { name: DRIVER_SQL_METRICS.latencyMax },
    { name: DRIVER_SQL_METRICS.bytesIn },
    { name: DRIVER_SQL_METRICS.bytesOut },
  ];
}
