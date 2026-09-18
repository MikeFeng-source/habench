/** Optional cluster /ts/query SQL overview (when target exposes it). */

export const CLUSTER_SQL_METRICS = {
  select: "cr.node.sql.select.count",
  insert: "cr.node.sql.insert.count",
  update: "cr.node.sql.update.count",
  delete: "cr.node.sql.delete.count",
  latencyP99: "cr.node.sql.service.latency-p99",
} as const;

export const CLUSTER_SQL_LABELS: Record<string, string> = {
  [CLUSTER_SQL_METRICS.select]: "查询",
  [CLUSTER_SQL_METRICS.insert]: "插入",
  [CLUSTER_SQL_METRICS.update]: "更新",
  [CLUSTER_SQL_METRICS.delete]: "删除",
  [CLUSTER_SQL_METRICS.latencyP99]: "P99 延迟",
};

export const CLUSTER_SQL_COLORS: Record<string, string> = {
  [CLUSTER_SQL_METRICS.select]: "#5F6C87",
  [CLUSTER_SQL_METRICS.insert]: "#4E9FD1",
  [CLUSTER_SQL_METRICS.update]: "#F2BE2C",
  [CLUSTER_SQL_METRICS.delete]: "#F16969",
  [CLUSTER_SQL_METRICS.latencyP99]: "#49D990",
};

export function buildClusterSqlOverviewQueries(): { name: string }[] {
  return [
    { name: CLUSTER_SQL_METRICS.select },
    { name: CLUSTER_SQL_METRICS.insert },
    { name: CLUSTER_SQL_METRICS.update },
    { name: CLUSTER_SQL_METRICS.delete },
  ];
}

export function buildClusterSqlLatencyQueries(): { name: string }[] {
  return [{ name: CLUSTER_SQL_METRICS.latencyP99 }];
}

export function buildClusterSqlTsQueries(): { name: string }[] {
  return [...buildClusterSqlOverviewQueries(), ...buildClusterSqlLatencyQueries()];
}
