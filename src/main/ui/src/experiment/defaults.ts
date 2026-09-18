import { ExperimentStartRequest } from "../api";

export const DEFAULT_TSBS = {
  tsbsHome: "",
  target: "postgresql",
  useCase: "cpu-only",
  scale: 100,
  seed: 123,
  timestampStart: "2016-01-01T00:00:00Z",
  timestampEnd: "2016-01-02T00:00:00Z",
  generateData: true,
  workers: 4,
  batchSize: 1000,
  reportingPeriodSec: 10,
  dbName: "benchmark",
  user: "postgres",
  password: "postgres",
  insertType: "9091",
  runQueries: false,
};

export const DEFAULT_SYSBENCH = {
  tables: 4,
  tableSize: 10000,
  threads: 16,
  reportIntervalSec: 10,
  rangeSize: 100,
  recreateSchema: false,
  tablePrefix: "sbtest",
};

/** Default UI form: single-node PostgreSQL-compatible JDBC (edit for your cluster). */
export const DEFAULT_EXPERIMENT: ExperimentStartRequest = {
  experiment: {
    name: "ui-experiment",
    driver: {
      type: "tpcc",
      propertiesFile: "props.postgresql.local",
    },
    governor: {
      enabled: false,
      targetTps: 0,
      nopmLimitPerWarehouse: 0,
      adjustIntervalSec: 10,
      minThinkMultiplier: 0.1,
      maxThinkMultiplier: 50,
    },
    phases: {
      warmingUpSec: 90,
      steadySec: 45,
      postSteadySec: 45,
      rampupMinsOverride: 1,
      runMinsOverride: 1440,
      recoveryStableSec: 30,
      recoveryTimeoutSec: 600,
      degradeDetectTimeoutSec: 120,
      quiesceDrainSec: 10,
      quiesceBeforeFault: false,
      steadyTpsSampleSec: 20,
    },
    chaos: {
      enabled: false,
      mode: "noop",
      bladeTarget: "local",
      scenario: "kill-db-process",
      bladePath: "auto",
      processName: "",
      processId: "",
      signal: "9",
      networkInterface: "eth0",
      delayTimeMs: "3000",
      localPort: "5432",
      autoDestroy: true,
    },
    snapshot: {
      enabled: true,
      tables: ["bmsql_history", "bmsql_oorder", "bmsql_order_line"],
    },
    verify: {
      enabled: true,
      maxRowDelta: 0,
      maxRpoRequests: -1,
      accountingHa: false,
    },
    connectionStrategy: "multi-host",
    connectionRetries: 5,
    connectionRetryDelayMs: 2000,
    connections: [
      {
        name: "db-primary",
        url: "jdbc:postgresql://127.0.0.1:5432/postgres?sslmode=disable",
        driver: "org.postgresql.Driver",
        user: "postgres",
        password: "postgres",
        role: "primary",
        failover: "on-error",
      },
    ],
  },
};
