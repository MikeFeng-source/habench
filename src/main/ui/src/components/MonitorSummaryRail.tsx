import React from "react";
import {
  BenchmarkContext,
  BenchmarkEndpoint,
  ExperimentCurrent,
  StatusSnapshot,
} from "../api";
import { formatMetricFixed1 } from "../metrics/formatMetric";
import {
  isSysbenchRunning,
  isTsbsRunning,
  isTpccRunning,
} from "../metrics/driverStatus";
import { resolveOverviewTarget } from "../metrics/resolveBenchmarkOverview";
import { resolveTestKind, testKindLabel } from "../metrics/resolveTestKind";
import { tsbsPhaseLabel } from "../metrics/tsbsConstants";
import { JdbcEndpointPoolRow } from "./JdbcPoolPanel";

export type DriverSection = "tpcc" | "sysbench" | "tsbs" | "none";

interface MonitorSummaryRailProps {
  snap: StatusSnapshot;
  driverSnap: StatusSnapshot;
  experiment: ExperimentCurrent | null;
  benchmarkContext: BenchmarkContext | null;
  driverType?: string;
  driverSection: DriverSection;
  endpoints: JdbcEndpointPoolRow[];
  totalOpen?: number;
}

function shortUrl(url: string, max = 40): string {
  const u = displayUrl(url);
  return u.length > max ? `${u.slice(0, max - 1)}…` : u;
}

/** Strip jdbc scheme for display; keep host/db/query. */
function displayUrl(url: string): string {
  return url.replace(/^jdbc:[a-z0-9+.-]+:\/\//i, "");
}

function endpointLabel(ep: BenchmarkEndpoint, i: number): string {
  return ep.name?.trim() || `ep-${i}`;
}

/** Fixed driver KPI rows — always the same four slots so the rail does not collapse. */
function driverStats(
  section: DriverSection,
  snap: StatusSnapshot,
  idle: boolean,
): Array<{
  title: string;
  value: string;
  hint?: string;
  tone?: "ok" | "warn" | "error" | "neutral";
}> {
  const zero = idle || section === "none";
  const tps = zero ? 0 : (snap.tps ?? 0);
  const totalOps = zero
    ? 0
    : section === "tsbs"
      ? (snap.inserts_total ?? 0)
      : (snap.total_transactions ?? 0);
  const errors = zero ? 0 : (snap.total_errors ?? 0);
  const workers = zero ? 0 : (snap.sut_threads ?? 0);

  return [
    {
      title: "TPS",
      value: formatMetricFixed1(tps),
      hint: "transactions / s",
      tone: zero || tps <= 0 ? "neutral" : "ok",
    },
    {
      title: "Total Ops",
      value: totalOps.toLocaleString(),
      hint: "累计SQL操作",
      tone: zero || totalOps <= 0 ? "neutral" : "ok",
    },
    {
      title: "Errors",
      value: String(errors),
      hint: "累计失败",
      tone: errors > 0 ? "error" : "ok",
    },
    {
      title: "Workers",
      value: String(workers),
      hint: "worker threads",
      tone: workers > 0 ? "ok" : "neutral",
    },
  ];
}

export default function MonitorSummaryRail({
  snap,
  driverSnap,
  experiment,
  benchmarkContext,
  driverType,
  driverSection,
  endpoints,
  totalOpen,
}: MonitorSummaryRailProps) {
  const loadRunning =
    isTpccRunning(snap) || isSysbenchRunning(snap) || isTsbsRunning(snap);
  // When not actively load-testing, overview identity fields show IDLE (not last-run leftovers).
  const idle = !loadRunning;
  const overview = resolveOverviewTarget(idle, snap, experiment, benchmarkContext);
  const testKind = resolveTestKind(idle, snap, experiment);

  const dbProduct = overview.dbProduct;
  const dbVersion = overview.dbVersion;
  const targetEndpoints = overview.endpoints;
  const openTotal = idle
    ? 0
    : totalOpen != null
      ? totalOpen
      : endpoints.reduce((sum, r) => sum + (Number(r.open) || 0), 0);
  const jdbcDriver = overview.jdbcDriver;
  const overviewDriverType = idle
    ? "IDLE"
    : (driverType || (driverSection === "none" ? "IDLE" : driverSection));
  const overviewPhase = idle
    ? "IDLE"
    : (driverSection === "tsbs"
      ? tsbsPhaseLabel(snap.phase)
      : (snap.phase || "IDLE"));
  const poolEndpoints = idle ? [] : endpoints;
  const stats = driverStats(driverSection, driverSnap, idle);

  return (
    <aside className="monitor-summary-rail">
      <section className="summary-section">
        <div className="summary-label">概览</div>

        <SummaryStat title="压测类型" value={overviewDriverType} tone={idle ? "neutral" : "ok"} />
        <SummaryStat
          title="测试类型"
          value={testKindLabel(testKind)}
          tone={idle || testKind === "IDLE" ? "neutral" : "ok"}
        />
        <SummaryStat
          title="压测数据库"
          value={dbProduct}
          hint={!idle && overview.schema ? `库名: ${overview.schema}` : undefined}
          tone={idle || dbProduct === "IDLE" ? "neutral" : "ok"}
        />
        <SummaryStat
          title="压测数据库版本"
          value={dbVersion || "—"}
          tone={idle || !dbVersion || dbVersion === "IDLE" || dbVersion === "—" ? "neutral" : "ok"}
        />
        <SummaryStat
          title="驱动版本"
          value={jdbcDriver}
          valueTitle={
            !idle && overview.jdbcDriverClass ? overview.jdbcDriverClass : undefined
          }
          tone={idle || jdbcDriver === "IDLE" ? "neutral" : "ok"}
        />
        <SummaryStat title="Phase" value={overviewPhase} tone={idle ? "neutral" : "ok"} />

        <div className="summary-stat">
          <div className="summary-stat__title">压测地址</div>
          {idle || targetEndpoints.length === 0 ? (
            <div className="summary-stat__value summary-stat__value--block">
              {idle ? "IDLE" : "—"}
            </div>
          ) : (
            <ul className="summary-endpoint-list">
              {targetEndpoints.map((ep, i) => {
                const full = displayUrl(ep.url);
                const label = endpointLabel(ep, i);
                return (
                  <li key={`${label}-${ep.url}`}>
                    <span className="summary-endpoint-name" title={label}>
                      {label}
                    </span>
                    <code className="summary-endpoint-url" title={full}>
                      {shortUrl(ep.url)}
                    </code>
                  </li>
                );
              })}
            </ul>
          )}
        </div>
      </section>

      <section className="summary-section summary-section--driver-stats">
        <div className="summary-label">发压驱动统计</div>
        {stats.map((s) => (
          <SummaryStat
            key={s.title}
            title={s.title}
            value={s.value}
            hint={s.hint}
            tone={s.tone}
          />
        ))}
      </section>

      <section className="summary-section">
        <div className="summary-label">JDBC 连接</div>
        <SummaryStat
          title="Open Connections"
          value={String(openTotal)}
          hint={
            poolEndpoints.length > 0
              ? `${poolEndpoints.length} 个节点`
              : undefined
          }
          tone={openTotal > 0 ? "ok" : "neutral"}
        />
        {poolEndpoints.length === 0 ? (
          <div className="summary-stat">
            <div className="summary-stat__hint">发压启动后显示各节点连接数</div>
          </div>
        ) : (
          poolEndpoints.map((ep) => {
            const hostLabel = ep.name || (ep.url ? shortUrl(ep.url, 28) : `ep-${ep.index}`);
            const fullUrl = ep.url ? displayUrl(ep.url) : undefined;
            return (
              <SummaryStat
                key={`${ep.index}-${hostLabel}`}
                title={hostLabel}
                value={String(Number(ep.open) || 0)}
                hint={ep.blacklisted ? "blacklisted" : "连接"}
                hintTitle={ep.blacklisted ? undefined : fullUrl}
                tone={ep.blacklisted ? "warn" : Number(ep.open) > 0 ? "ok" : "neutral"}
              />
            );
          })
        )}
      </section>
    </aside>
  );
}

function SummaryStat({
  title,
  value,
  valueTitle,
  hint,
  hintTitle,
  tone = "ok",
}: {
  title: string;
  value: string;
  /** Native tooltip on the value (e.g. full JDBC class name). */
  valueTitle?: string;
  hint?: string;
  /** Native tooltip when hint is truncated */
  hintTitle?: string;
  tone?: "ok" | "warn" | "error" | "neutral";
}) {
  return (
    <div className={`summary-stat summary-stat--${tone}`}>
      <div className="summary-stat__body">
        <span className="summary-stat__title" title={title}>{title}</span>
        <span className="summary-stat__value" title={valueTitle || value}>{value}</span>
      </div>
      {hint ? (
        <div className="summary-stat__hint" title={hintTitle || hint}>
          {hint}
        </div>
      ) : null}
    </div>
  );
}
