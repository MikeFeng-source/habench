export interface DriverStatementRow {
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
  statementType?: string;
  serviceLatMs: number;
}

export async function fetchDriverStatements(): Promise<{ rows: DriverStatementRow[] }> {
  const res = await fetch("/api/driver/statements");
  const data = await res.json();
  if (!res.ok) {
    throw new Error(data?.error ?? `statements failed: ${res.status}`);
  }
  const rows = (data.rows ?? []) as DriverStatementRow[];
  return { rows };
}
