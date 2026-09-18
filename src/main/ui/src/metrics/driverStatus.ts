import { ExperimentCurrent, StatusSnapshot } from "../api";
import { isSysbenchMode } from "./sysbenchConstants";
import { isTsbsMode } from "./tsbsConstants";

const TPCC_RUNNING_PHASES = new Set(["RAMPUP", "MEASURING"]);
const SYSBENCH_RUNNING_PHASES = new Set(["RUNNING", "PREPARING"]);
const TSBS_RUNNING_PHASES = new Set(["RUNNING", "PREPARING", "LOADING", "QUERYING", "GENERATING"]);
const ACTIVE_EXPERIMENT_PHASES = new Set([
  "PREPARING",
  "WARMING_UP",
  "STEADY",
  "FAULT_INJECTING",
  "DEGRADED",
  "RECOVERING",
  "STEADY_POST",
  "VERIFYING",
]);

/** Snapshots whose now_ms is older than this are treated as not running (stale ingest). */
const SNAPSHOT_FRESH_MS = 20_000;

function isFreshSnapshot(snap?: StatusSnapshot | null): boolean {
  if (!snap) {
    return false;
  }
  const nowMs = Number(snap.now_ms);
  if (!Number.isFinite(nowMs) || nowMs <= 0) {
    return true;
  }
  return Date.now() - nowMs <= SNAPSHOT_FRESH_MS;
}

export function isTpccMode(mode?: string): boolean {
  return mode === "TPCC" || mode === "LOAD";
}

export function isTpccRunning(snap?: StatusSnapshot | null): boolean {
  if (!snap || !isFreshSnapshot(snap)) {
    return false;
  }
  const phase = (snap.phase ?? "").toUpperCase();
  if (snap.mode === "LOAD") {
    return phase !== "DONE" && phase !== "INIT" && phase !== "STOPPED";
  }
  if (snap.mode !== "TPCC") {
    return false;
  }
  return TPCC_RUNNING_PHASES.has(phase);
}

export function isSysbenchRunning(snap?: StatusSnapshot | null): boolean {
  if (!snap || !isSysbenchMode(snap.mode) || !isFreshSnapshot(snap)) {
    return false;
  }
  return SYSBENCH_RUNNING_PHASES.has((snap.phase ?? "").toUpperCase());
}

export function isExperimentDriverRunning(
  experiment: ExperimentCurrent | null | undefined,
  driverType: "sysbench" | "tpcc" | "tsbs",
): boolean {
  if (!experiment?.experiment_id || !experiment.phase) {
    return false;
  }
  if (!ACTIVE_EXPERIMENT_PHASES.has(experiment.phase)) {
    return false;
  }
  const dt = (experiment.driver_type ?? "").toLowerCase();
  if (driverType === "sysbench") {
    return dt === "sysbench";
  }
  if (driverType === "tsbs") {
    return dt === "tsbs";
  }
  return dt === "tpcc";
}

export function isTpccNavActive(
  snap: StatusSnapshot | null | undefined,
  experiment?: ExperimentCurrent | null,
): boolean {
  return isTpccRunning(snap) || isExperimentDriverRunning(experiment, "tpcc");
}

export function isSysbenchNavActive(
  snap: StatusSnapshot | null | undefined,
  experiment?: ExperimentCurrent | null,
): boolean {
  return isSysbenchRunning(snap) || isExperimentDriverRunning(experiment, "sysbench");
}

const EMPTY_TPCC_SNAPSHOT: StatusSnapshot = {
  mode: "TPCC",
  phase: "INIT",
  warehouses: 0,
  now_ms: 0,
  tps: 0,
  nopm: 0,
  nopm_per_warehouse: 0,
  nopm_limit: 12.86,
  sut_queue_depth: 0,
  total_transactions: 0,
  total_errors: 0,
  sut_threads: 0,
};

const EMPTY_SYSBENCH_SNAPSHOT: StatusSnapshot = {
  mode: "SYSBENCH",
  phase: "INIT",
  warehouses: 0,
  now_ms: 0,
  tps: 0,
  total_transactions: 0,
  total_errors: 0,
  sut_threads: 0,
};

/** Snapshot scoped to the TPC-C page (ignores Sysbench / idle global snap). */
export function tpccPageSnap(snap: StatusSnapshot | null): StatusSnapshot {
  if (snap && isTpccMode(snap.mode)) {
    return snap;
  }
  return { ...EMPTY_TPCC_SNAPSHOT, now_ms: snap?.now_ms ?? Date.now() };
}

/** Snapshot scoped to the Sysbench page (ignores TPC-C / idle global snap). */
export function sysbenchPageSnap(snap: StatusSnapshot | null): StatusSnapshot {
  if (snap && isSysbenchMode(snap.mode)) {
    return snap;
  }
  return { ...EMPTY_SYSBENCH_SNAPSHOT, now_ms: snap?.now_ms ?? Date.now() };
}

export function isTsbsRunning(snap?: StatusSnapshot | null): boolean {
  if (!snap || !isTsbsMode(snap.mode) || !isFreshSnapshot(snap)) {
    return false;
  }
  return TSBS_RUNNING_PHASES.has((snap.phase ?? "").toUpperCase());
}

export function isTsbsNavActive(
  snap: StatusSnapshot | null | undefined,
  experiment?: ExperimentCurrent | null,
): boolean {
  return isTsbsRunning(snap) || isExperimentDriverRunning(experiment, "tsbs");
}

const EMPTY_TSBS_SNAPSHOT: StatusSnapshot = {
  mode: "TSBS",
  phase: "INIT",
  warehouses: 0,
  now_ms: 0,
  tps: 0,
  total_transactions: 0,
  total_errors: 0,
  sut_threads: 0,
  inserts_total: 0,
  inserts_per_sec: 0,
};

export function tsbsPageSnap(snap: StatusSnapshot | null): StatusSnapshot {
  if (snap && isTsbsMode(snap.mode)) {
    return snap;
  }
  return { ...EMPTY_TSBS_SNAPSHOT, now_ms: snap?.now_ms ?? Date.now() };
}

export function blockingDriverForTsbs(snap: StatusSnapshot | null): string | null {
  if (snap && isSysbenchMode(snap.mode) && isSysbenchRunning(snap)) {
    return "Sysbench";
  }
  if (snap?.mode === "TPCC" && isTpccRunning(snap)) {
    return "TPC-C";
  }
  if (snap?.mode === "LOAD") {
    return "TPC-C 数据加载";
  }
  return null;
}

export function blockingDriverForTpcc(snap: StatusSnapshot | null): string | null {
  if (snap && isSysbenchMode(snap.mode) && isSysbenchRunning(snap)) {
    return "Sysbench";
  }
  if (snap && isTsbsMode(snap.mode) && isTsbsRunning(snap)) {
    return "TSBS";
  }
  return null;
}

export function blockingDriverForSysbench(snap: StatusSnapshot | null): string | null {
  if (snap && isTsbsMode(snap.mode) && isTsbsRunning(snap)) {
    return "TSBS";
  }
  if (snap?.mode === "TPCC" && isTpccRunning(snap)) {
    return "TPC-C";
  }
  if (snap?.mode === "LOAD") {
    return "TPC-C 数据加载";
  }
  return null;
}
