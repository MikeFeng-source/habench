import React, { useEffect, useRef, useState } from "react";
import { StatusSnapshot, ExperimentCurrent } from "../api";
import { formatMetricFixed1 } from "../metrics/formatMetric";

interface LoadProgressPanelProps {
  snap: StatusSnapshot | null;
  experiment?: ExperimentCurrent | null;
  warehousesTarget?: number;
  loadLabel?: string;
  enabled: boolean;
  onEnabledChange: (v: boolean) => void;
  /** Compact layout for monitor page (rail or top bar) */
  variant?: "default" | "rail" | "bar";
  /** Called when initial-load progress visibility changes. */
  onBusyChange?: (busy: boolean) => void;
}

export function isInitialLoadBusy(
  snap: StatusSnapshot | null | undefined,
  experiment: ExperimentCurrent | null | undefined,
  _enabled?: boolean,
): boolean {
  if (!snap && experiment?.phase !== "PREPARING") return false;
  const mode = (snap?.mode ?? "").toUpperCase();
  const isLoad = mode === "LOAD";
  const isTsbs = mode === "TSBS";
  const preparing = experiment?.phase === "PREPARING" || snap?.phase === "PREPARING";
  const tsbsPhase = (snap?.phase ?? "").toUpperCase();
  if (isLoad || preparing) return true;
  if (isTsbs && tsbsPhase !== "INIT" && tsbsPhase !== "IDLE" && tsbsPhase !== "READY") {
    return true;
  }
  return false;
}

function formatElapsed(ms: number): string {
  if (ms < 0 || !Number.isFinite(ms)) return "0s";
  const sec = Math.floor(ms / 1000);
  if (sec < 60) return `${sec}s`;
  const min = Math.floor(sec / 60);
  const rem = sec % 60;
  if (min < 60) return `${min}m ${rem}s`;
  const hr = Math.floor(min / 60);
  return `${hr}h ${min % 60}m`;
}

/** Latest PREPARING start ts from experiment timeline. */
function preparingStartedMs(
  experiment: ExperimentCurrent | null | undefined,
): number | null {
  const timeline = experiment?.timeline;
  if (!timeline || timeline.length === 0) return null;
  for (let i = timeline.length - 1; i >= 0; i--) {
    if (timeline[i].phase === "PREPARING") {
      return timeline[i].ts;
    }
  }
  return null;
}

/**
 * Completed PREPARING duration: from PREPARING event to the next different phase.
 * Returns null while still in PREPARING or if PREPARING never appeared.
 */
function preparingCompletedMs(
  experiment: ExperimentCurrent | null | undefined,
): number | null {
  const timeline = experiment?.timeline;
  if (!timeline || timeline.length === 0) return null;
  let prepIdx = -1;
  for (let i = timeline.length - 1; i >= 0; i--) {
    if (timeline[i].phase === "PREPARING") {
      prepIdx = i;
      break;
    }
  }
  if (prepIdx < 0) return null;
  const start = timeline[prepIdx].ts;
  for (let i = prepIdx + 1; i < timeline.length; i++) {
    if (timeline[i].phase !== "PREPARING") {
      return Math.max(0, timeline[i].ts - start);
    }
  }
  return null;
}

export default function LoadProgressPanel({
  snap,
  experiment,
  warehousesTarget,
  loadLabel,
  enabled,
  onEnabledChange,
  variant = "default",
  onBusyChange,
}: LoadProgressPanelProps) {
  const isLoad = snap?.mode === "LOAD";
  const isTsbs = snap?.mode === "TSBS";
  const preparing = experiment?.phase === "PREPARING" || snap?.phase === "PREPARING";
  const tsbsPhase = (snap?.phase ?? "").toUpperCase();

  const whDone = snap?.warehouses_completed ?? 0;
  const whTotal = warehousesTarget ?? snap?.warehouses ?? 0;
  const whPct = whTotal > 0 ? Math.min(100, (whDone / whTotal) * 100) : 0;

  const schemaDone = snap?.schema_tables_completed ?? 0;
  const schemaTotal = snap?.schema_tables_total ?? 0;
  const schemaPct =
    schemaTotal > 0 ? Math.min(100, (schemaDone / schemaTotal) * 100) : 0;

  const insertsTotal = snap?.inserts_total ?? 0;
  const loadRate = snap?.inserts_per_sec ?? 0;

  const showProgress = isInitialLoadBusy(snap, experiment);
  const bar = variant === "bar";
  const compact = variant === "rail" || bar;

  const busySinceRef = useRef<number | null>(null);
  const [nowTick, setNowTick] = useState(() => Date.now());
  const [frozenElapsedMs, setFrozenElapsedMs] = useState<number | null>(null);
  const prevExpIdRef = useRef(experiment?.experiment_id);

  useEffect(() => {
    onBusyChange?.(showProgress);
  }, [showProgress, onBusyChange]);

  useEffect(() => {
    if (prevExpIdRef.current !== experiment?.experiment_id) {
      prevExpIdRef.current = experiment?.experiment_id;
      busySinceRef.current = null;
      setFrozenElapsedMs(null);
    }
  }, [experiment?.experiment_id]);

  useEffect(() => {
    if (showProgress) {
      if (busySinceRef.current == null) {
        busySinceRef.current = preparingStartedMs(experiment) ?? Date.now();
      }
      setFrozenElapsedMs(null);
      const id = window.setInterval(() => setNowTick(Date.now()), 1000);
      return () => window.clearInterval(id);
    }
    if (busySinceRef.current != null) {
      const ms = Date.now() - busySinceRef.current;
      busySinceRef.current = null;
      setFrozenElapsedMs(ms);
    }
    return undefined;
    // Only toggle on busy edge; timeline supplies absolute start when available.
    // eslint-disable-next-line react-hooks/exhaustive-deps -- experiment polled every few seconds
  }, [showProgress]);

  useEffect(() => {
    const phase = (experiment?.phase ?? "").toUpperCase();
    if (!experiment || phase === "" || phase === "IDLE" || phase === "INIT") {
      busySinceRef.current = null;
      setFrozenElapsedMs(null);
    }
  }, [experiment, experiment?.phase]);

  const startedAt =
    preparingStartedMs(experiment) ?? busySinceRef.current ?? nowTick;
  const completedFromTimeline = preparingCompletedMs(experiment);
  const finalElapsedMs =
    completedFromTimeline ?? (!showProgress ? frozenElapsedMs : null);

  const elapsedLabel = showProgress
    ? formatElapsed(Math.max(0, nowTick - startedAt))
    : finalElapsedMs != null
      ? formatElapsed(finalElapsedMs)
      : "";
  let statusLabel = "";
  let statusValue = "";
  let progressPct: number | null = null;

  if (showProgress) {
    if (isLoad && whTotal > 0) {
      statusLabel = "Warehouse";
      statusValue = `${whDone} / ${whTotal}`;
      progressPct = whPct;
    } else if (isLoad) {
      statusLabel = "插入";
      statusValue = `${formatMetricFixed1(loadRate)}/s`;
    } else if (preparing && !isTsbs && schemaTotal > 0) {
      statusLabel = "Schema";
      statusValue = `${schemaDone}/${schemaTotal}`;
      progressPct = schemaPct;
    } else if (preparing && !isTsbs) {
      statusLabel = "Schema";
      statusValue = "进行中…";
    } else if (isTsbs && (tsbsPhase === "PREPARING" || tsbsPhase === "GENERATING")) {
      statusLabel = "TSBS";
      statusValue = tsbsPhase === "GENERATING" ? "生成中…" : "准备中…";
    } else if (isTsbs && tsbsPhase === "LOADING") {
      statusLabel = "tsbs_load";
      statusValue = `${formatMetricFixed1(loadRate)}/s`;
    } else if (isTsbs && tsbsPhase === "QUERYING") {
      statusLabel = "查询";
      statusValue = "压测中…";
    }
  }

  if (bar) {
    const showElapsed = !!elapsedLabel;
    return (
      <div
        className={`load-options-panel load-options-panel--bar${
          showProgress ? " load-options-panel--busy" : ""
        }`}
      >
        <label className="load-options-check" title={loadLabel || undefined}>
          <input
            type="checkbox"
            checked={enabled}
            onChange={(e) => onEnabledChange(e.target.checked)}
          />
          <span>启用初始加载</span>
        </label>
        {!showProgress && loadLabel && (
          <span className="load-options-hint" title={loadLabel}>
            {loadLabel}
          </span>
        )}
        <div
          className={`monitor-load-bar__status${
            showProgress || showElapsed ? " monitor-load-bar__status--active" : ""
          }`}
          aria-live="polite"
        >
          {showProgress ? (
            <>
              {statusLabel ? (
                <span className="load-progress-label">{statusLabel}</span>
              ) : null}
              {progressPct != null ? (
                <div className="load-progress-bar-wrap">
                  <div className="load-progress-bar" style={{ width: `${progressPct}%` }} />
                </div>
              ) : null}
              {statusValue ? (
                <span className={`load-progress-value${preparing ? " live-pulse" : ""}`}>
                  {statusValue}
                </span>
              ) : null}
              <span className="load-progress-elapsed" title="初始化已用时">
                已用时 {elapsedLabel}
              </span>
            </>
          ) : showElapsed ? (
            <span className="load-progress-elapsed" title="初始化总耗时">
              初始化耗时 {elapsedLabel}
            </span>
          ) : null}
        </div>
      </div>
    );
  }

  return (
    <div
      className={`load-options-panel load-options-panel--${variant}${
        showProgress ? " load-options-panel--busy" : ""
      }`}
    >
      <label className="load-options-check">
        <input type="checkbox" checked={enabled} onChange={(e) => onEnabledChange(e.target.checked)} />
        <span>启用初始加载</span>
      </label>
      {loadLabel && <span className="load-options-hint">{loadLabel}</span>}

      {showProgress && (
        <div className="load-progress">
          {isLoad && whTotal > 0 && (
            <div className="load-progress-row">
              <span className="load-progress-label">Warehouse</span>
              <div className="load-progress-bar-wrap">
                <div className="load-progress-bar" style={{ width: `${whPct}%` }} />
              </div>
              <span className="load-progress-value">{whDone} / {whTotal}</span>
            </div>
          )}
          {isLoad && (
            <div className="load-progress-row">
              <span className="load-progress-label">插入速率</span>
              <span className="load-progress-value">{formatMetricFixed1(loadRate)} rows/s</span>
              <span className="load-progress-value muted">{insertsTotal.toLocaleString()} total</span>
            </div>
          )}
          {preparing && !isLoad && !isTsbs && (
            <div className="load-progress-row">
              <span className="load-progress-label">Schema / 灌数</span>
              {schemaTotal > 0 ? (
                <>
                  <div className="load-progress-bar-wrap">
                    <div className="load-progress-bar" style={{ width: `${schemaPct}%` }} />
                  </div>
                  <span className="load-progress-value live-pulse">
                    表 {schemaDone} / {schemaTotal}
                  </span>
                </>
              ) : (
                <span className="load-progress-value live-pulse">进行中…</span>
              )}
              <span className="load-progress-elapsed">已用时 {elapsedLabel}</span>
              {!compact && (
                <span className="load-progress-value muted">
                  建表并灌数可能较久；完成后自动进入发压
                </span>
              )}
            </div>
          )}
          {isTsbs && (tsbsPhase === "PREPARING" || tsbsPhase === "GENERATING") && (
            <div className="load-progress-row">
              <span className="load-progress-label">TSBS 数据</span>
              <span className="load-progress-value live-pulse">
                {tsbsPhase === "GENERATING" ? "生成中…" : "准备中…"}
              </span>
              <span className="load-progress-elapsed">已用时 {elapsedLabel}</span>
            </div>
          )}
          {isTsbs && tsbsPhase === "LOADING" && (
            <div className="load-progress-row">
              <span className="load-progress-label">tsbs_load</span>
              <span className="load-progress-value">{formatMetricFixed1(loadRate)} rows/s</span>
              <span className="load-progress-value muted">{insertsTotal.toLocaleString()} rows</span>
              <span className="load-progress-elapsed">已用时 {elapsedLabel}</span>
            </div>
          )}
          {isTsbs && tsbsPhase === "QUERYING" && (
            <div className="load-progress-row">
              <span className="load-progress-label">查询</span>
              <span className="load-progress-value live-pulse">压测中…</span>
            </div>
          )}
        </div>
      )}

      {!showProgress && finalElapsedMs != null && (
        <p className="load-options-idle">
          初始化耗时 {formatElapsed(finalElapsedMs)}
        </p>
      )}

      {enabled && !showProgress && finalElapsedMs == null && (
        <p className="load-options-idle">
          {compact
            ? "已启用，请到「实验配置」启动实验。"
            : "已启用。请到「实验配置」启动实验（TPC-C 需勾选/同步 prepareSchema）。装数阶段会显示进度与已用时；若库中已有数据会跳过灌数。"}
        </p>
      )}
    </div>
  );
}
