import React from "react";
import { BenchmarkEndpoint } from "../api";

interface BenchmarkTargetPanelProps {
  database?: string;
  endpoints?: BenchmarkEndpoint[];
  driverType?: string;
}

export default function BenchmarkTargetPanel({
  database,
  endpoints,
  driverType,
}: BenchmarkTargetPanelProps) {
  const hasBenchmark = Boolean(database) || (endpoints != null && endpoints.length > 0);
  if (!hasBenchmark) {
    return null;
  }

  return (
    <div className="benchmark-target-panel">
      <dl className="benchmark-target-list">
        {driverType && (
          <>
            <dt>压测类型</dt>
            <dd>{driverType}</dd>
          </>
        )}
        <dt>压测数据库</dt>
        <dd>{database ?? "—"}</dd>
        <dt>压测地址</dt>
        <dd>
          {endpoints != null && endpoints.length > 0 ? (
            <ul className="benchmark-target-urls">
              {endpoints.map((ep) => (
                <li key={`${ep.name}-${ep.url}`}>
                  {ep.name ? <span className="benchmark-target-name">{ep.name}</span> : null}
                  <code>{ep.url}</code>
                </li>
              ))}
            </ul>
          ) : (
            "—"
          )}
        </dd>
      </dl>
    </div>
  );
}
