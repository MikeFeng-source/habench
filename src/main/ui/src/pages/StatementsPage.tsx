import React, { useEffect, useMemo, useState } from "react";
import { fetchDriverStatements, DriverStatementRow } from "../api/driverStatements";
import { formatMetric, formatMetricFixed1 } from "../metrics/formatMetric";

function rowsMeanTitle(type?: string): string {
  if (type === "SELECT") {
    return "平均返回行数";
  }
  if (type === "INSERT" || type === "UPDATE" || type === "DELETE") {
    return "平均影响行数";
  }
  return "平均行数";
}

function shortQuery(query: string, max = 120): string {
  const oneLine = query.replace(/\s+/g, " ").trim();
  if (oneLine.length <= max) return oneLine;
  return oneLine.slice(0, max - 1) + "…";
}

export default function StatementsPage() {
  const [rows, setRows] = useState<DriverStatementRow[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState("");
  const [sortKey, setSortKey] = useState<"serviceLatMs" | "count">("serviceLatMs");
  const [sortAsc, setSortAsc] = useState(false);

  const refresh = () => {
    setLoading(true);
    fetchDriverStatements()
      .then((data) => {
        setRows(data.rows);
        setError(null);
      })
      .catch((e) => {
        setError(e instanceof Error ? e.message : String(e));
        setRows([]);
      })
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    refresh();
    const id = setInterval(refresh, 5000);
    return () => clearInterval(id);
  }, []);

  const filtered = useMemo(() => {
    let list = rows;
    if (search.trim()) {
      const q = search.toLowerCase();
      list = list.filter(
        (r) =>
          r.query.toLowerCase().includes(q) ||
          r.user.toLowerCase().includes(q) ||
          (r.database && r.database.toLowerCase().includes(q)),
      );
    }
    list = [...list].sort((a, b) => {
      const av = sortKey === "count" ? a.count : a.serviceLatMs;
      const bv = sortKey === "count" ? b.count : b.serviceLatMs;
      return sortAsc ? av - bv : bv - av;
    });
    return list;
  }, [rows, search, sortKey, sortAsc]);

  const toggleSort = (key: "serviceLatMs" | "count") => {
    if (sortKey === key) {
      setSortAsc(!sortAsc);
    } else {
      setSortKey(key);
      setSortAsc(false);
    }
  };

  return (
    <>
      <div className="statements-toolbar">
        <span className="statements-source">数据源: 发压端 JDBC 语句统计</span>
        <input
          className="statements-search"
          type="search"
          placeholder="搜索语句 / 用户"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
        />
        <button type="button" className="btn-secondary" onClick={refresh} disabled={loading}>
          刷新
        </button>
      </div>

      {error && <div className="error-banner">{error}</div>}
      {loading && rows.length === 0 && !error && (
        <div className="info-banner">正在加载语句统计…</div>
      )}

      <div className="chart-panel chart-panel--table statements-table-panel">
        <h2>SQL 语句统计</h2>
        <p className="chart-hint">
          发压端采集的 SQL 模板与执行时延（含 JDBC 与网络）。同类语句（如不同 sbtest 表）已合并。
          SELECT 为平均返回行数，INSERT/UPDATE/DELETE 为平均影响行数。
        </p>
        <table className="latency-table statement-table">
          <thead>
            <tr>
              <th>语句</th>
              <th>事务</th>
              <th>用户</th>
              <th>数据库</th>
              <th className="sortable-th" onClick={() => toggleSort("count")}>
                执行次数{sortKey === "count" ? (sortAsc ? " ↑" : " ↓") : ""}
              </th>
              <th>失败</th>
              <th>重试</th>
              <th>行数(均)</th>
              <th className="sortable-th" onClick={() => toggleSort("serviceLatMs")}>
                时延(均){sortKey === "serviceLatMs" ? (sortAsc ? " ↑" : " ↓") : ""}
              </th>
            </tr>
          </thead>
          <tbody>
            {filtered.length === 0 && !loading ? (
              <tr>
                <td colSpan={9}>无语句记录（发压后刷新查看）</td>
              </tr>
            ) : (
              filtered.slice(0, 200).map((row) => (
                <tr key={row.id}>
                  <td className="statement-cell">
                    <code title={row.query}>{shortQuery(row.query)}</code>
                  </td>
                  <td>{row.implicitTxn ? "隐式" : "显式"}</td>
                  <td>{row.user}</td>
                  <td>{row.database || "—"}</td>
                  <td>{row.count.toLocaleString()}</td>
                  <td>{row.failedCount}</td>
                  <td>{row.retries}</td>
                  <td title={rowsMeanTitle(row.statementType)}>{formatMetric(row.rowsMean)}</td>
                  <td>{formatMetricFixed1(row.serviceLatMs)} ms</td>
                </tr>
              ))
            )}
          </tbody>
        </table>
        {filtered.length > 200 && (
          <p className="chart-hint">仅展示前 200 条，请用搜索缩小范围（共 {filtered.length} 条）。</p>
        )}
      </div>
    </>
  );
}
