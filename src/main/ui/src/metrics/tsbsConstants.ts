import { UI_COLORS } from "../theme/chartTheme";

export const TSBS_MODE = "TSBS";

export function isTsbsMode(mode?: string): boolean {
  return mode === TSBS_MODE;
}

export const TSBS_ACCENT = {
  rowsPerSec: UI_COLORS.link,
  metricsPerSec: UI_COLORS.healthy,
  rowsTotal: "#4E9FD1",
  workers: "#5F6C87",
} as const;

export const TSBS_PHASE_LABELS: Record<string, string> = {
  INIT: "初始化",
  PREPARING: "准备中",
  GENERATING: "生成数据",
  READY: "就绪",
  LOADING: "灌数中",
  QUERYING: "查询压测",
  RUNNING: "运行中",
  DONE: "已完成",
  STOPPED: "已停止",
  FAILED: "失败",
  IDLE: "空闲",
};

export function tsbsPhaseLabel(phase?: string): string {
  if (!phase) return "—";
  const key = phase.toUpperCase();
  return TSBS_PHASE_LABELS[key] ?? phase;
}

export function isTsbsActivePhase(phase?: string): boolean {
  const p = (phase ?? "").toUpperCase();
  return (
    p === "PREPARING"
    || p === "GENERATING"
    || p === "LOADING"
    || p === "QUERYING"
    || p === "RUNNING"
  );
}

export function buildTsbsTsQueries() {
  return [
    { name: "bmsql.tsbs.rows.per_sec" },
    { name: "bmsql.tsbs.metrics.per_sec" },
    { name: "bmsql.tsbs.rows.total" },
    { name: "bmsql.tsbs.metrics.total" },
    { name: "bmsql.tsbs.workers" },
  ];
}
