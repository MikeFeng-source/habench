/** Shared prefs so driver pages and experiment-config agree on “load data first”. */

const KEY_TPCC_PREPARE = "habench.ui.tpcc.prepareSchema";
const KEY_SYSBENCH_RECREATE = "habench.ui.sysbench.recreateSchema";
const KEY_TSBS_GENERATE = "habench.ui.tsbs.generateData";

function readBool(key: string, fallback: boolean): boolean {
  try {
    const v = localStorage.getItem(key);
    if (v === null) {
      return fallback;
    }
    return v === "1" || v === "true";
  } catch {
    return fallback;
  }
}

function writeBool(key: string, value: boolean): void {
  try {
    localStorage.setItem(key, value ? "1" : "0");
  } catch {
    /* ignore quota / private mode */
  }
}

export function getTpccPrepareSchemaPref(fallback = false): boolean {
  return readBool(KEY_TPCC_PREPARE, fallback);
}

export function setTpccPrepareSchemaPref(value: boolean): void {
  writeBool(KEY_TPCC_PREPARE, value);
}

export function getSysbenchRecreateSchemaPref(fallback = false): boolean {
  return readBool(KEY_SYSBENCH_RECREATE, fallback);
}

export function setSysbenchRecreateSchemaPref(value: boolean): void {
  writeBool(KEY_SYSBENCH_RECREATE, value);
}

export function getTsbsGenerateDataPref(fallback = true): boolean {
  return readBool(KEY_TSBS_GENERATE, fallback);
}

export function setTsbsGenerateDataPref(value: boolean): void {
  writeBool(KEY_TSBS_GENERATE, value);
}
