export interface ClusterStatementRow {
  id: string;
  query: string;
  app: string;
  user: string;
  database: string;
  implicitTxn: boolean;
  count: number;
  failedCount: number;
  retries: number;
  rowsMean: number;
  serviceLatMs: number;
}

interface RawStatementEntry {
  key?: {
    keyData?: {
      query?: string;
      app?: string;
      user?: string;
      database?: string;
      implicitTxn?: boolean;
    };
    key_data?: {
      query?: string;
      app?: string;
      user?: string;
      database?: string;
      implicit_txn?: boolean;
      implicitTxn?: boolean;
    };
    nodeId?: number;
    node_id?: number;
  };
  stats?: {
    count?: string | number;
    firstAttemptCount?: string | number;
    first_attempt_count?: string | number;
    failedCount?: string | number;
    failed_count?: string | number;
    numRows?: { mean?: number };
    num_rows?: { mean?: number };
    serviceLat?: { mean?: number };
    service_lat?: { mean?: number };
  };
}

function pickKeyData(entry: RawStatementEntry) {
  return entry.key?.keyData ?? entry.key?.key_data ?? {};
}

function pickStats(entry: RawStatementEntry) {
  return entry.stats ?? {};
}

function toRows(raw: RawStatementEntry[]): ClusterStatementRow[] {
  const agg = new Map<string, ClusterStatementRow>();

  for (const entry of raw) {
    const kd = pickKeyData(entry);
    const st = pickStats(entry);
    const query = kd.query ?? "";
    if (!query) continue;

    const user = kd.user ?? "";
    const database = kd.database ?? "";
    const app = kd.app ?? "";
    const implicitTxn = Boolean(kd.implicitTxn ?? (kd as { implicit_txn?: boolean }).implicit_txn);
    const aggKey = `${query}|${user}|${database}|${implicitTxn}`;

    const count = longToNum(st.count as string | number);
    const first = longToNum((st.firstAttemptCount ?? st.first_attempt_count) as string | number);
    const failed = longToNum((st.failedCount ?? st.failed_count) as string | number);
    const rowsMean = st.numRows?.mean ?? st.num_rows?.mean ?? 0;
    // statements API: service_lat.mean is often in seconds
    const serviceLatSec = st.serviceLat?.mean ?? st.service_lat?.mean ?? 0;
    const serviceLatMs = serviceLatSec * 1000;

    const existing = agg.get(aggKey);
    if (!existing) {
      agg.set(aggKey, {
        id: aggKey,
        query,
        app,
        user,
        database,
        implicitTxn,
        count,
        failedCount: failed,
        retries: Math.max(0, count - first),
        rowsMean,
        serviceLatMs,
      });
    } else {
      const totalCount = existing.count + count;
      existing.count = totalCount;
      existing.failedCount += failed;
      existing.retries += Math.max(0, count - first);
      existing.rowsMean = totalCount > 0
        ? (existing.rowsMean * (totalCount - count) + rowsMean * count) / totalCount
        : 0;
      existing.serviceLatMs = totalCount > 0
        ? (existing.serviceLatMs * (totalCount - count) + serviceLatMs * count) / totalCount
        : 0;
    }
  }

  return Array.from(agg.values());
}

function longToNum(v: string | number | undefined): number {
  if (v == null) return 0;
  if (typeof v === "number") return v;
  const n = Number(v);
  return Number.isFinite(n) ? n : 0;
}

export async function fetchClusterStatements(): Promise<{ rows: ClusterStatementRow[] }> {
  const res = await fetch("/api/cluster/statements");
  const data = await res.json();
  if (!res.ok) {
    throw new Error(data?.error ?? `statements failed: ${res.status}`);
  }
  const statements = (data.statements ?? []) as RawStatementEntry[];
  return { rows: toRows(statements) };
}
