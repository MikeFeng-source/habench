import React from "react";
import { StatusSnapshot } from "../api";

export interface JdbcEndpointPoolRow {
  index?: number;
  name?: string;
  url?: string;
  open?: number;
  blacklisted?: boolean;
}

interface JdbcPoolPanelProps {
  endpoints?: JdbcEndpointPoolRow[] | null;
  totalOpen?: number;
}

export default function JdbcPoolPanel({ endpoints, totalOpen }: JdbcPoolPanelProps) {
  const rows = endpoints ?? [];
  const total =
    totalOpen != null
      ? totalOpen
      : rows.reduce((sum, r) => sum + (Number(r.open) || 0), 0);

  return (
    <div className="jdbc-pool-panel">
      <div className="section-heading-inline">
        <h2 className="section-inline-title">发压端 JDBC 连接</h2>
        <span className="section-inline-hint">各节点当前持有连接数（worker 粘性连接）</span>
      </div>
      {rows.length === 0 ? (
        <div className="info-banner">暂无 JDBC 端点连接统计（发压启动后显示）。</div>
      ) : (
        <div className="cards">
          <div className="card">
            <div className="label">Open Connections</div>
            <div className="value">{total}</div>
            <div className="sub">{rows.length} endpoint(s)</div>
          </div>
          {rows.map((ep) => (
            <div
              key={`${ep.index}-${ep.name}`}
              className={`card ${ep.blacklisted ? "warn" : "ok"}`}
            >
              <div className="label">{ep.name || `ep-${ep.index}`}</div>
              <div className="value">{Number(ep.open) || 0}</div>
              <div className="sub">
                {ep.blacklisted ? "blacklisted" : "连接"}
                {ep.url ? ` · ${shortUrl(ep.url)}` : ""}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

function shortUrl(url: string): string {
  try {
    const u = url.replace(/^jdbc:(mysql|postgresql):\/\//i, "");
    return u.length > 48 ? `${u.slice(0, 45)}…` : u;
  } catch {
    return url;
  }
}

/** Read pool rows from status snapshot (ingest / local). */
export function jdbcEndpointsFromSnap(snap: StatusSnapshot | null | undefined): JdbcEndpointPoolRow[] {
  const raw = snap?.jdbc_endpoints;
  if (!Array.isArray(raw)) {
    return [];
  }
  return raw as JdbcEndpointPoolRow[];
}
