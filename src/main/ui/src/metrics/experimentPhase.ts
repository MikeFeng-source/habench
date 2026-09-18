/** Terminal phases for HA experiment UI (incl. API-rewritten INTERRUPTED). */
export function isTerminalExperimentPhase(phase?: string | null): boolean {
  return phase === "COMPLETED" || phase === "FAILED" || phase === "INTERRUPTED";
}

/** Sidebar「实验中」badge: live load + non-terminal experiment state. */
export function isExperimentNavActive(
  experimentId: string | undefined,
  phase: string | undefined,
  loadRunning: boolean,
): boolean {
  return (
    Boolean(experimentId) &&
    loadRunning &&
    phase !== "IDLE" &&
    !isTerminalExperimentPhase(phase)
  );
}

export interface ExperimentChartWindow {
  startMs: number;
  endMs: number;
  rangeMs: number;
}

/**
 * Chart / TS query window for the HA experiment page.
 * Always derived from the experiment timeline (no user time-range control).
 */
export function experimentChartWindow(exp: {
  phase?: string;
  timeline?: { ts: number }[];
} | null | undefined): ExperimentChartWindow {
  const timeline = exp?.timeline;
  if (!timeline || timeline.length === 0) {
    const endMs = Date.now();
    const startMs = endMs - 60_000;
    return { startMs, endMs, rangeMs: 60_000 };
  }
  const startMs = timeline[0].ts - 30_000;
  const endMs = isTerminalExperimentPhase(exp?.phase)
    ? timeline[timeline.length - 1].ts + 60_000
    : Date.now();
  return {
    startMs,
    endMs,
    rangeMs: Math.max(60_000, endMs - startMs),
  };
}
