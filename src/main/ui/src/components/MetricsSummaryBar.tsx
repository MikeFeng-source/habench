import React from "react";
import { StatusSnapshot } from "../api";
import { SB_TX_LABELS, SB_TX_TYPES, isSysbenchMode } from "../metrics/sysbenchConstants";
import { formatMetric, formatMetricFixed1 } from "../metrics/formatMetric";

const TX_TYPES = ["NEW_ORDER", "PAYMENT", "ORDER_STATUS", "STOCK_LEVEL", "DELIVERY", "DELIVERY_BG"];

interface SummaryStatProps {
  title: string;
  value: React.ReactNode;
  modifier?: "ok" | "warn" | "error" | "neutral";
  hint?: string;
}

function SummaryStat({ title, value, modifier, hint }: SummaryStatProps) {
  const mod = modifier ? ` summary-stat--${modifier}` : "";
  return (
    <div className={`summary-stat${mod}`}>
      <div className="summary-stat__body">
        <span className="summary-stat__title">{title}</span>
        <span className="summary-stat__value">{value}</span>
      </div>
      {hint && <span className="summary-stat__hint">{hint}</span>}
    </div>
  );
}

interface MetricsSummaryBarProps {
  snap: StatusSnapshot;
}

export default function MetricsSummaryBar({ snap }: MetricsSummaryBarProps) {
  const isLoad = snap.mode === "LOAD";
  const isSysbench = isSysbenchMode(snap.mode);
  const nopmOk = (snap.nopm_per_warehouse ?? 0) <= (snap.nopm_limit ?? 12.86);
  const errors = snap.total_errors ?? 0;

  if (isLoad) {
    const progress = snap.warehouses > 0
      ? ((snap.warehouses_completed ?? 0) / snap.warehouses) * 100
      : 0;
    return (
      <div className="summary-section">
        <div className="summary-label">概览</div>
        <SummaryStat title="Insert Rate" value={`${formatMetricFixed1(snap.inserts_per_sec ?? 0)} rows/s`} modifier="ok" />
        <SummaryStat title="Inserts Total" value={(snap.inserts_total ?? 0).toLocaleString()} />
        <SummaryStat
          title="Warehouses"
          value={`${snap.warehouses_completed ?? 0} / ${snap.warehouses}`}
          hint={`${formatMetricFixed1(progress)}% complete`}
        />
        <SummaryStat title="Load Workers" value={snap.load_workers ?? 0} />
        <SummaryStat title="Phase" value={snap.phase} />
      </div>
    );
  }

  if (isSysbench) {
    const latencyStats = SB_TX_TYPES.map((tt) => {
      const ewma = snap.ewma_latency_sec?.[tt] ?? 0;
      return { tt, ewma };
    }).sort((a, b) => b.ewma - a.ewma);
    const maxLatency = latencyStats[0];

    return (
      <div className="summary-section">
        <div className="summary-label">Sysbench 概览</div>
        <SummaryStat title="TPS" value={formatMetricFixed1(snap.tps ?? 0)} modifier="ok" />
        <SummaryStat
          title="Total Ops"
          value={(snap.total_transactions ?? 0).toLocaleString()}
          hint="cumulative sysbench operations"
        />
        <SummaryStat
          title="Errors"
          value={errors}
          modifier={errors > 0 ? "error" : "ok"}
          hint="failed operations"
        />
        <SummaryStat
          title="Max Latency (EWMA)"
          value={maxLatency ? `${formatMetricFixed1(maxLatency.ewma)}s` : "—"}
          modifier="neutral"
          hint={maxLatency ? SB_TX_LABELS[maxLatency.tt] : undefined}
        />
        <SummaryStat title="Workers" value={snap.sut_threads ?? 0} />
        <SummaryStat title="Phase" value={snap.phase} />
      </div>
    );
  }

  const latencyStats = TX_TYPES.map((tt) => {
    const ewma = snap.ewma_latency_sec?.[tt] ?? 0;
    return { tt, ewma };
  }).sort((a, b) => b.ewma - a.ewma);
  const maxLatency = latencyStats[0];

  return (
    <div className="summary-section">
      <div className="summary-label">概览</div>
      <SummaryStat title="tpmC (NOPM)" value={formatMetric(snap.nopm ?? 0)} modifier="neutral" />
      <SummaryStat title="TPS" value={formatMetricFixed1(snap.tps ?? 0)} />
      <SummaryStat
        title="tpmC / Warehouse"
        value={formatMetricFixed1(snap.nopm_per_warehouse ?? 0)}
        modifier={nopmOk ? "ok" : "warn"}
        hint={`limit ${snap.nopm_limit ?? 12.86}`}
      />
      <SummaryStat
        title="时延 (EWMA)"
        value={maxLatency ? `${formatMetricFixed1(maxLatency.ewma)}s` : "—"}
        modifier="neutral"
        hint={maxLatency ? maxLatency.tt.replace(/_/g, " ") : undefined}
      />
      <SummaryStat title="SUT Queue" value={snap.sut_queue_depth ?? 0} />
      <SummaryStat
        title="Errors"
        value={errors}
        modifier={errors > 0 ? "error" : "ok"}
        hint={`${snap.total_transactions ?? 0} tx total`}
      />
      <SummaryStat title="Warehouses" value={snap.warehouses} hint={`${snap.sut_threads ?? 0} SUT threads`} />
      <SummaryStat title="Phase" value={snap.phase} />
    </div>
  );
}
