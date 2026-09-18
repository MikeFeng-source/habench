export interface StatusSnapshot {
  mode?: string;
  phase: string;
  warehouses: number;
  now_ms: number;
  // TPCC
  run_id?: number;
  sut_threads?: number;
  tps?: number;
  nopm?: number;
  nopm_per_warehouse?: number;
  nopm_limit?: number;
  sut_queue_depth?: number;
  total_transactions?: number;
  total_errors?: number;
  ewma_latency_sec?: Record<string, number>;
  tx_count_by_type?: Record<string, number>;
  /** LOAD / schema prepare progress (sysbench tables or tpcc warehouses). */
  warehouses_completed?: number;
  load_workers?: number;
  inserts_total?: number;
  inserts_per_sec?: number;
  /** Sysbench recreateSchema / seed: tables finished vs target. */
  schema_tables_completed?: number;
  schema_tables_total?: number;
  // TSBS
  tsbs_metrics_total?: number;
  tsbs_metrics_per_sec?: number;
  tsbs_message?: string;
  /** Client-side open JDBC connections per endpoint (JdbcEndpointManager). */
  jdbc_endpoints?: Array<{
    index?: number;
    name?: string;
    url?: string;
    open?: number;
    blacklisted?: boolean;
  }>;
  jdbc_connections_open_total?: number;
  /** JDBC client jar label with version, e.g. mysql-connector-java-8.0.23 */
  jdbc_driver?: string;
  jdbc_driver_class?: string;
  /** Normalized DB product: mysql / postgresql / tidb / … */
  db_product?: string;
  /** Server version from DatabaseMetaData.getDatabaseProductVersion() */
  db_version?: string;
  /** steady | stress — rate-limited vs unlimited */
  test_kind?: string;
}

export interface TimeSeriesQueryRequest {
  start_nanos: number;
  end_nanos: number;
  sample_nanos: number;
  queries: { name: string; aggregation?: "avg" | "last" | "max" | "sum" }[];
}

export interface DataPoint {
  timestamp_nanos: number;
  value: number;
}

export interface TimeSeriesQueryResponse {
  results: {
    query: { name: string };
    datapoints: DataPoint[];
  }[];
}

export async function fetchSnapshot(): Promise<StatusSnapshot> {
  const res = await fetch("/api/status/snapshot");
  if (!res.ok) {
    throw new Error(`snapshot failed: ${res.status}`);
  }
  return res.json();
}

export async function queryTimeSeries(req: TimeSeriesQueryRequest): Promise<TimeSeriesQueryResponse> {
  const res = await fetch("/api/ts/query", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(req),
  });
  if (!res.ok) {
    throw new Error(`ts query failed: ${res.status}`);
  }
  return res.json();
}

export async function queryClusterTimeSeries(req: TimeSeriesQueryRequest): Promise<TimeSeriesQueryResponse> {
  const res = await fetch("/api/cluster/ts/query", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(req),
  });
  const data = await res.json();
  if (!res.ok) {
    throw new Error(data?.error ?? `cluster ts query failed: ${res.status}`);
  }
  return data as TimeSeriesQueryResponse;
}

export async function fetchClusterConfig(): Promise<BenchmarkContext> {
  const res = await fetch("/api/cluster/config");
  if (!res.ok) {
    throw new Error(`cluster config failed: ${res.status}`);
  }
  return res.json();
}

export interface BenchmarkEndpoint {
  name: string;
  url: string;
}

export interface BenchmarkContext {
  benchmark_database?: string;
  benchmark_endpoints?: BenchmarkEndpoint[];
  driver_type?: string;
  /** JDBC client jar label, e.g. postgresql-42.7.1 */
  jdbc_driver?: string;
  jdbc_driver_class?: string;
}

export type { DriverStatementRow } from "./api/driverStatements";
export { fetchDriverStatements } from "./api/driverStatements";

export interface ExperimentTimelineEvent {
  phase: string;
  ts: number;
  message: string;
}

export interface ExperimentMarker {
  ts: number;
  label: string;
  kind: "inject" | "degraded" | "recover" | "phase";
}

export interface ExperimentReportSummary {
  rto_ms: number;
  rpo_requests: number;
  rpo_data_rows: number;
  verify_passed?: boolean;
  verify_message?: string;
  steady_tps: number;
}

export interface SnapshotDiffRow {
  table: string;
  baseline_rows: number;
  post_rows: number;
  delta: number;
}

export interface InsertAuditRow {
  table: string;
  baseline_rows: number;
  post_rows: number;
  accounted_inserts: number;
  expected_rows: number;
  delta: number;
}

export interface ExperimentChaosInfo {
  mode?: string;
  scenario?: string;
  target_host?: string;
  uid?: string;
  command?: string;
  inject_message?: string;
  destroyed?: boolean;
}

export interface ExperimentCurrent {
  experiment_id?: string;
  name?: string;
  driver_type?: string;
  /** When true, PREPARING runs TPC-C LoadData (warehouse progress Mode=LOAD). */
  prepare_schema?: boolean;
  /** When true, Sysbench PREPARING drops/recreates tables and seeds data. */
  recreate_schema?: boolean;
  phase?: string;
  steady_tps?: number;
  fault_inject_ts?: number | null;
  fault_degraded_ts?: number | null;
  fault_recover_ts?: number | null;
  baseline_success_count?: number;
  post_success_count?: number;
  chaos_enabled?: boolean;
  /** Sysbench insert-only HA verify mode */
  insert_ha_verify?: boolean;
  chaos?: ExperimentChaosInfo;
  /** Static env from experiment ingest (JDBC endpoints, chaos SSH, …). */
  environment?: {
    connection_strategy?: string;
    connections?: Array<{
      name?: string;
      url?: string;
      driver?: string;
      user?: string;
      role?: string;
    }>;
  };
  governor?: {
    enabled?: boolean;
    targetTps?: number;
  };
  /** Workload knobs for reports (threads, tables, mix, …). */
  workload?: {
    driver_type?: string;
    threads?: number;
    tables?: number;
    table_size?: number;
    init_seed_rows?: number;
    mix_summary?: string;
    workers?: number;
    warehouses?: number;
    jdbc_endpoint_count?: number;
    [key: string]: unknown;
  };
  /** steady | stress from experiment config */
  test_kind?: string;
  failure_reason?: string;
  timeline?: ExperimentTimelineEvent[];
  markers?: ExperimentMarker[];
  report?: ExperimentReportSummary;
  verify?: {
    passed: boolean;
    message: string;
    rpo_requests: number;
    diffs: SnapshotDiffRow[];
    insert_audits?: InsertAuditRow[];
  };
}

export async function fetchExperimentCurrent(): Promise<ExperimentCurrent> {
  const res = await fetch("/api/experiments/current");
  if (!res.ok) {
    throw new Error(`experiment current failed: ${res.status}`);
  }
  return res.json();
}

export interface ChaosScenarioOption {
  id: string;
  label: string;
  reversible: boolean;
}

export interface ChaosScenariosResponse {
  scenarios: ChaosScenarioOption[];
  docker_scenarios: ChaosScenarioOption[];
  modes: string[];
}

export interface ExperimentStartRequest {
  experiment: {
    name: string;
    driver: {
      type: string;
      propertiesFile?: string;
      prepareSchema?: boolean;
      sysbench?: {
        tables: number;
        tableSize: number;
        threads: number;
        reportIntervalSec: number;
        rangeSize: number;
        recreateSchema: boolean;
        tablePrefix: string;
        mix?: {
          pointSelect: number;
          simpleRange: number;
          sumRange: number;
          orderRange: number;
          distinctRange: number;
          indexUpdate: number;
          nonIndexUpdate: number;
          delete: number;
          insert: number;
        };
      };
      tsbs?: {
        tsbsHome?: string;
        target?: string;
        useCase?: string;
        scale?: number;
        seed?: number;
        timestampStart?: string;
        timestampEnd?: string;
        logInterval?: string;
        dataFile?: string;
        generateData?: boolean;
        gzipData?: boolean;
        workers?: number;
        batchSize?: number;
        reportingPeriodSec?: number;
        doCreateDb?: boolean;
        dbName?: string;
        user?: string;
        password?: string;
        meHosts?: string[];
        mePorts?: number[];
        aeHost?: string;
        aePort?: number;
        insertType?: string;
        certDir?: string;
        prepareSize?: number;
        columns?: number;
        partition?: boolean;
        runQueries?: boolean;
        queryFile?: string;
        queryType?: string;
        queryCount?: number;
        queryHost?: string;
        queryPort?: number;
      };
    };
    governor: {
      enabled: boolean;
      targetTps: number;
      nopmLimitPerWarehouse: number;
      adjustIntervalSec: number;
      minThinkMultiplier: number;
      maxThinkMultiplier: number;
    };
    phases: {
      warmingUpSec: number;
      steadySec: number;
      postSteadySec: number;
      rampupMinsOverride: number;
      runMinsOverride: number;
      recoveryStableSec: number;
      recoveryTimeoutSec: number;
      degradeDetectTimeoutSec: number;
      /** Seconds to drain in-flight work when quiesceBeforeFault / snapshots. */
      quiesceDrainSec?: number;
      /**
       * When true, pause+drain before chaos inject then full reconnect.
       * Default false: keep load during fault (only broken workers reconnect).
       */
      quiesceBeforeFault?: boolean;
      /** Seconds to average TPS for steady baseline; 0 = single sample. */
      steadyTpsSampleSec?: number;
    };
    chaos: {
      enabled: boolean;
      mode: string;
      bladeTarget?: string;
      scenario: string;
      bladePath?: string;
      targetHost?: string;
      sshUser?: string;
      sshPort?: number;
      sshIdentityFile?: string;
      processName?: string;
      processId?: string;
      processIds?: string[];
      bladeTargets?: {
        bladeTarget?: string;
        targetHost?: string;
        sshUser?: string;
        sshPort?: number;
        sshIdentityFile?: string;
        bladePath?: string;
        processName?: string;
        processId?: string;
        processIds?: string[];
      }[];
      /** random (default): one bladeTargets host per inject; all: every host */
      targetSelection?: string;
      /** Cyclic fault: wait n → inject → wait n → recover; 0 = single-shot HA */
      cycleIntervalSec?: number;
      /** Keep fault this many seconds after inject before recover; 0 = same as cycleIntervalSec. */
      faultDurationSec?: number;
      cycleCount?: number;
      recoverCommand?: string;
      processCmd?: string;
      signal?: string;
      networkInterface?: string;
      delayTimeMs?: string;
      localPort?: string;
      autoDestroy?: boolean;
      command?: string;
      dockerComposeFile?: string;
      dockerProjectName?: string;
      containerPrefix?: string;
      targetContainer?: string;
      sqlPortBase?: number;
      autoStartCluster?: boolean;
      autoStopCluster?: boolean;
      autoRecoverContainer?: boolean;
    };
    snapshot: { enabled: boolean; tables?: string[] };
    verify: { enabled: boolean; maxRowDelta: number; maxRpoRequests?: number; accountingHa?: boolean };
    connectionStrategy?: string;
    connectionRetries?: number;
    connectionRetryDelayMs?: number;
    connections: {
      name: string;
      url: string;
      driver: string;
      user: string;
      password: string;
      role: string;
      failover: string;
    }[];
  };
}

export interface ExperimentStartResponse {
  started: boolean;
  name?: string;
  error?: string;
  preflight_failures?: string[];
}

export interface ExperimentStatusResponse {
  running: boolean;
  standalone_ui?: boolean;
  last_error?: string;
}

export async function fetchChaosScenarios(): Promise<ChaosScenariosResponse> {
  const res = await fetch("/api/chaos/scenarios");
  if (!res.ok) {
    throw new Error(`chaos scenarios failed: ${res.status}`);
  }
  return res.json();
}

export async function fetchExperimentStatus(): Promise<ExperimentStatusResponse> {
  const res = await fetch("/api/experiments/status");
  if (!res.ok) {
    throw new Error(`experiment status failed: ${res.status}`);
  }
  return res.json();
}

export async function startExperiment(
  body: ExperimentStartRequest,
): Promise<ExperimentStartResponse> {
  const headers: Record<string, string> = { "Content-Type": "application/json" };
  const token = getUiToken();
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }
  const res = await fetch("/api/experiments/start", {
    method: "POST",
    headers,
    body: JSON.stringify(body),
  });
  const data = (await res.json()) as ExperimentStartResponse;
  if (!res.ok && !data.error) {
    throw new Error(`start experiment failed: ${res.status}`);
  }
  return data;
}

/** Optional write-API token for non-loopback UI (localStorage key habench.ui.token). */
export function getUiToken(): string | null {
  try {
    const fromStorage = window.localStorage.getItem("habench.ui.token");
    if (fromStorage && fromStorage.trim()) {
      return fromStorage.trim();
    }
  } catch {
    /* ignore */
  }
  return null;
}

export function setUiToken(token: string | null): void {
  try {
    if (!token || !token.trim()) {
      window.localStorage.removeItem("habench.ui.token");
    } else {
      window.localStorage.setItem("habench.ui.token", token.trim());
    }
  } catch {
    /* ignore */
  }
}
