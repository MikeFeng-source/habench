import type {
  BenchmarkContext,
  BenchmarkEndpoint,
  ExperimentCurrent,
  StatusSnapshot,
} from "../api";

export interface OverviewTarget {
  /** DB product for 压测数据库, e.g. mysql / postgresql */
  dbProduct: string;
  /** Server version from JDBC DatabaseMetaData when available */
  dbVersion: string;
  /** Schema/db name in JDBC URL path (optional hint) */
  schema?: string;
  /** JDBC client jar label with version, e.g. mysql-connector-java-8.0.23 */
  jdbcDriver: string;
  jdbcDriverClass?: string;
  endpoints: BenchmarkEndpoint[];
}

/** Infer DB product / JDBC class / schema from a JDBC URL. */
export function inferTargetFromJdbcUrl(url: string): {
  product: string;
  driverClass: string;
  driverLabel: string;
  database: string;
} {
  const lower = (url || "").toLowerCase();
  let product = "unknown";
  let driverClass = "";
  let driverLabel = "jdbc";
  if (lower.includes("jdbc:mysql:") || lower.includes("jdbc:mariadb:")) {
    product = "mysql";
    driverClass = lower.includes("jdbc:mariadb:")
      ? "org.mariadb.jdbc.Driver"
      : "com.mysql.cj.jdbc.Driver";
    driverLabel = lower.includes("jdbc:mariadb:") ? "mariadb-java-client" : "mysql-connector-java";
    if (lower.includes("oceanbase") || lower.includes(":2881")) {
      product = "oceanbase";
    } else if (lower.includes(":4000") || lower.includes("tidb")) {
      product = "tidb";
    } else if (lower.includes("jdbc:mariadb:")) {
      product = "mariadb";
    }
  } else if (lower.includes("jdbc:postgresql:")) {
    product = "postgresql";
    driverClass = "org.postgresql.Driver";
    driverLabel = "postgresql";
    // KaiwuDB / CockroachDB / Yugabyte: PG wire; JDBC metadata often still says "PostgreSQL".
    // Lab: Kaiwu 26267–26269; Cockroach default 26257 or lab 26367–26369; Yugabyte YSQL 5433.
    if (
      /:2636\d\b/.test(lower)
      || /:26257\b/.test(lower)
      || lower.includes("cockroach")
    ) {
      product = "cockroachdb";
    } else if (
      /:2626\d\b/.test(lower)
      || lower.includes("kaiwu")
    ) {
      product = "kaiwudb";
    } else if (
      /:5433\b/.test(lower)
      || lower.includes("yugabyte")
    ) {
      product = "yugabyte";
    }
  } else if (lower.includes("jdbc:oceanbase:") || lower.includes(":2881")) {
    product = "oceanbase";
    driverClass = "com.mysql.cj.jdbc.Driver";
    driverLabel = "mysql-connector-java";
  } else if (lower.includes(":4000") || lower.includes("tidb")) {
    product = "tidb";
    driverClass = "com.mysql.cj.jdbc.Driver";
    driverLabel = "mysql-connector-java";
  } else if (
    /:2636\d\b/.test(lower)
    || /:26257\b/.test(lower)
    || lower.includes("cockroach")
  ) {
    product = "cockroachdb";
    driverClass = "org.postgresql.Driver";
    driverLabel = "postgresql";
  } else if (/:2626\d\b/.test(lower) || lower.includes("kaiwu")) {
    product = "kaiwudb";
    driverClass = "org.postgresql.Driver";
    driverLabel = "postgresql";
  } else if (/:5433\b/.test(lower) || lower.includes("yugabyte")) {
    product = "yugabyte";
    driverClass = "org.postgresql.Driver";
    driverLabel = "postgresql";
  }

  let database = "";
  const m = url.match(/jdbc:[^:]+?:\/\/[^/]+\/([^?;]+)/i);
  if (m && m[1]) {
    database = decodeURIComponent(m[1]);
  }
  return { product, driverClass, driverLabel, database };
}

/**
 * JDBC metadata for wire-compatible peers often lies (MySQL for TiDB/OB, PostgreSQL for KaiwuDB).
 * Prefer URL-inferred product when snap only has the generic wire name.
 */
export function reconcileDbProduct(
  snapProduct: string | undefined,
  inferredProduct: string | undefined,
): string {
  const snap = (snapProduct || "").trim().toLowerCase();
  const inferred = (inferredProduct || "").trim().toLowerCase();
  const wireGeneric =
    snap === "" ||
    snap === "mysql" ||
    snap === "mariadb" ||
    snap === "postgresql" ||
    snap === "postgres";
  if (
    (inferred === "tidb"
      || inferred === "oceanbase"
      || inferred === "kaiwudb"
      || inferred === "cockroachdb"
      || inferred === "yugabyte")
    && wireGeneric
  ) {
    return inferred;
  }
  return snap || inferred || "—";
}

/** Expand postgresql multi-host URLs into one endpoint row per host:port. */
export function expandJdbcEndpoints(
  endpoints: BenchmarkEndpoint[],
): BenchmarkEndpoint[] {
  const out: BenchmarkEndpoint[] = [];
  for (const ep of endpoints) {
    const url = ep.url || "";
    const hosts = listPostgresqlHosts(url);
    if (hosts.length <= 1) {
      out.push(ep);
      continue;
    }
    const pathQuery = url.replace(/^jdbc:postgresql:\/\/[^/?]+/i, "");
    for (const host of hosts) {
      out.push({
        name: host,
        url: `jdbc:postgresql://${host}${pathQuery || "/"}`,
      });
    }
  }
  return out;
}

function listPostgresqlHosts(url: string): string[] {
  const m = url.match(/^jdbc:postgresql:\/\/([^/?]+)/i);
  if (!m || !m[1] || !m[1].includes(",")) {
    return [];
  }
  return m[1]
    .split(",")
    .map((h) => h.trim())
    .filter(Boolean);
}

/**
 * Prefer live experiment ingest / snapshot pool endpoints over UI-local
 * {@code /api/cluster/config} (which often falls back to props.postgresql.local).
 */
export function resolveOverviewTarget(
  idle: boolean,
  snap: StatusSnapshot | null | undefined,
  experiment: ExperimentCurrent | null | undefined,
  benchmarkContext: BenchmarkContext | null | undefined,
): OverviewTarget {
  if (idle) {
    return { dbProduct: "IDLE", dbVersion: "IDLE", jdbcDriver: "IDLE", endpoints: [] };
  }

  const snapDriver =
    typeof snap?.jdbc_driver === "string" && snap.jdbc_driver.trim()
      ? snap.jdbc_driver.trim()
      : undefined;
  const snapDriverClass =
    typeof snap?.jdbc_driver_class === "string" && snap.jdbc_driver_class.trim()
      ? snap.jdbc_driver_class.trim()
      : undefined;
  const snapProduct =
    typeof snap?.db_product === "string" && snap.db_product.trim()
      ? snap.db_product.trim().toLowerCase()
      : undefined;
  const snapVersionRaw =
    typeof snap?.db_version === "string" && snap.db_version.trim()
      ? snap.db_version.trim()
      : undefined;

  const fromExperiment = experiment?.environment?.connections ?? [];
  if (fromExperiment.length > 0) {
    const endpoints: BenchmarkEndpoint[] = expandJdbcEndpoints(
      fromExperiment
        .filter((c) => c.url)
        .map((c) => ({ name: c.name || "ep", url: c.url! })),
    );
    const first = fromExperiment[0];
    const inferred = inferTargetFromJdbcUrl(first.url || "");
    const product = reconcileDbProduct(snapProduct, inferred.product);
    const driverClass = first.driver || snapDriverClass || inferred.driverClass;
    return {
      dbProduct: product,
      dbVersion: sanitizeDbVersion(product, snapVersionRaw),
      schema: inferred.database || undefined,
      jdbcDriver: snapDriver || inferred.driverLabel,
      jdbcDriverClass: driverClass || undefined,
      endpoints,
    };
  }

  const fromSnap = snap?.jdbc_endpoints ?? [];
  if (fromSnap.length > 0) {
    const endpoints: BenchmarkEndpoint[] = expandJdbcEndpoints(
      fromSnap
        .filter((e) => e.url)
        .map((e) => ({ name: e.name || `ep-${e.index ?? 0}`, url: e.url! })),
    );
    const inferred = inferTargetFromJdbcUrl(endpoints[0].url);
    const product = reconcileDbProduct(snapProduct, inferred.product);
    return {
      dbProduct: product,
      dbVersion: sanitizeDbVersion(product, snapVersionRaw),
      schema: inferred.database || undefined,
      jdbcDriver: snapDriver || inferred.driverLabel,
      jdbcDriverClass: snapDriverClass || inferred.driverClass || undefined,
      endpoints,
    };
  }

  if (benchmarkContext?.benchmark_endpoints?.length) {
    const inferred = inferTargetFromJdbcUrl(benchmarkContext.benchmark_endpoints[0]?.url || "");
    const product = reconcileDbProduct(snapProduct, inferred.product);
    return {
      dbProduct: product,
      dbVersion: sanitizeDbVersion(product, snapVersionRaw),
      schema: benchmarkContext.benchmark_database || inferred.database || undefined,
      jdbcDriver: snapDriver || benchmarkContext.jdbc_driver || "—",
      jdbcDriverClass: snapDriverClass || benchmarkContext.jdbc_driver_class,
      endpoints: expandJdbcEndpoints(benchmarkContext.benchmark_endpoints),
    };
  }

  return {
    dbProduct: snapProduct || "—",
    dbVersion: sanitizeDbVersion(snapProduct, snapVersionRaw),
    jdbcDriver: snapDriver || "—",
    jdbcDriverClass: snapDriverClass,
    endpoints: [],
  };
}

/** Shorten / drop wire-compat lies; empty string = hide in UI. */
export function sanitizeDbVersion(
  product: string | undefined,
  version: string | undefined,
): string {
  const raw = (version || "").trim();
  if (!raw || raw === "—" || raw === "-" || raw.toUpperCase() === "NA") {
    return "";
  }
  const low = raw.toLowerCase();
  const p = (product || "").trim().toLowerCase();
  const maxLen = 48;

  const shorten = (s: string) => {
    const one = s.replace(/\s+/g, " ").trim();
    return one.length <= maxLen ? one : "";
  };

  if (p === "cockroachdb") {
    if (!low.includes("cockroach")) return "";
    const m = raw.match(/CockroachDB[^0-9]*v?(\d+\.\d+\.\d+)/i);
    return m ? `v${m[1]}` : shorten(raw);
  }
  if (p === "kaiwudb") {
    if (!low.includes("kaiwu") && !low.includes("kwbase")) return "";
    return shorten(raw);
  }
  if (p === "yugabyte") {
    if (!low.includes("yugabyte") && !low.includes("-yb-")) return "";
    const m = raw.match(/YB-([0-9]+(?:\.[0-9]+)*(?:-b[0-9]+)?)/i);
    return m ? `YB-${m[1]}` : "";
  }
  if (p === "tidb") {
    if (!low.includes("tidb")) return "";
    const m = raw.match(/TiDB[_-]?v?([0-9]+(?:\.[0-9]+)*)/i);
    return m ? `TiDB-v${m[1]}` : shorten(raw);
  }
  if (p === "oceanbase") {
    if (!low.includes("oceanbase")) return "";
    const m = raw.match(/OceanBase[^\s]*?(?:_CE)?[_-]?v?([0-9]+(?:\.[0-9]+)*)/i);
    return m ? `OceanBase ${m[1]}` : shorten(raw);
  }
  if (p === "tdengine") {
    if (!low.includes("tdengine") && !low.includes("taos")) return "";
    return shorten(raw);
  }
  return shorten(raw);
}
