import React, { useMemo } from "react";
import { ExperimentCurrent } from "../api";
import ExperimentTimelineChart, { TpsChartPoint } from "../components/ExperimentTimelineChart";
import MetricTooltipCard from "../components/MetricTooltipCard";
import { formatMetric, formatMetricFixed1 } from "../metrics/formatMetric";
import { haMetricSpecs } from "../metrics/haMetricSpecs";
import {
  experimentChartWindow,
  isTerminalExperimentPhase,
} from "../metrics/experimentPhase";

const PHASE_LABELS: Record<string, string> = {
  CREATED: "已创建",
  PREPARING: "准备中",
  WARMING_UP: "预热",
  STEADY: "稳态基线",
  FAULT_INJECTING: "故障注入",
  DEGRADED: "业务跌落",
  RECOVERING: "恢复中",
  STEADY_POST: "恢复后稳态",
  VERIFYING: "一致性验证",
  COMPLETED: "已完成",
  FAILED: "失败",
  INTERRUPTED: "已中断",
};

function phaseClass(phase?: string): string {
  if (!phase) return "";
  if (phase === "COMPLETED") return "phase-ok";
  if (phase === "FAILED" || phase === "INTERRUPTED") return "phase-fail";
  if (phase === "FAULT_INJECTING" || phase === "DEGRADED") return "phase-warn";
  if (phase === "RECOVERING" || phase === "WARMING_UP") return "phase-active";
  return "phase-neutral";
}

function formatDuration(ms: number): string {
  if (ms < 0) return "—";
  if (ms < 1000) return `${ms} ms`;
  if (ms < 60_000) return `${(ms / 1000).toFixed(1)} s`;
  return `${(ms / 60_000).toFixed(1)} min`;
}

function consistencyVerifyState(exp: ExperimentCurrent): boolean | undefined {
  if (exp.verify != null) {
    return exp.verify.passed;
  }
  return exp.report?.verify_passed;
}

function formatClock(ts: number): string {
  return new Date(ts).toLocaleTimeString(undefined, {
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
  });
}

interface ExperimentPageProps {
  experiment: ExperimentCurrent | null;
  tpsData: TpsChartPoint[];
  formatChartTime: (ms: number) => string;
}

export default function ExperimentPage({
  experiment,
  tpsData,
  formatChartTime,
}: ExperimentPageProps) {
  const hasExperiment = Boolean(experiment?.experiment_id);

  const insertHa = Boolean(experiment?.insert_ha_verify);
  const specs = useMemo(() => haMetricSpecs(insertHa), [insertHa]);

  if (!hasExperiment) {
    return (
      <div className="info-banner">
        当前没有进行中的 HA 实验。请通过实验配置页或{" "}
        <code>./runExperiment.sh profiles/experiment-sysbench-pg-local.example.yaml</code>{" "}
        启动实验；运行期间本页将自动展示时间线与 TPS 叠加曲线。
      </div>
    );
  }

  const exp = experiment!;
  const report = exp.report;
  const verifyState = consistencyVerifyState(exp);
  const timeline = exp.timeline ?? [];
  const markers = exp.markers ?? [];
  const chartWindow = experimentChartWindow(exp);
  const terminal = isTerminalExperimentPhase(exp.phase);
  const steadyTpsRaw = exp.steady_tps ?? report?.steady_tps;
  const steadyTpsValue =
    typeof steadyTpsRaw === "number" && Number.isFinite(steadyTpsRaw) && steadyTpsRaw > 0
      ? steadyTpsRaw
      : null;
  const steadyTpsDisplay =
    steadyTpsValue != null
      ? formatMetricFixed1(steadyTpsValue)
      : exp.phase === "STEADY" || exp.phase === "WARMING_UP" || exp.phase === "PREPARING"
        ? "采样中…"
        : "—";
  const targetTpsRaw = exp.governor?.targetTps;
  const limitTps =
    exp.governor?.enabled &&
    typeof targetTpsRaw === "number" &&
    Number.isFinite(targetTpsRaw) &&
    targetTpsRaw > 0
      ? targetTpsRaw
      : null;
  const expectedSteadyLabel =
    limitTps != null
      ? `预期稳态 ≈${formatMetricFixed1(limitTps)}（限速）`
      : exp.test_kind === "stress"
        ? "预期稳态：满速（不限速）"
        : "预期稳态：未配置限速";
  const steadyTpsSub =
    steadyTpsValue == null
      ? "等待 STEADY 阶段采样完成后显示（用于恢复判定基准）"
      : limitTps != null
        ? `限制 TPS ${formatMetricFixed1(limitTps)} · ${expectedSteadyLabel} · 上值为实测基线（RTO）`
        : `${expectedSteadyLabel} · 上值为实测基线（RTO）`;

  const rpoReqSpec = specs.rpo_requests;
  const rpoDataSpec = specs.rpo_data;

  return (
    <>
      <div className="experiment-header">
        <div>
          <h2 className="experiment-title">{exp.name}</h2>
          <p className="experiment-meta">
            <span className="experiment-id">{exp.experiment_id}</span>
            {exp.chaos_enabled && (
              <span className="experiment-tag">
                {exp.chaos?.scenario ?? "chaos"} · {exp.chaos?.mode ?? "enabled"}
              </span>
            )}
            {insertHa && <span className="experiment-tag">insert HA 校验</span>}
            {exp.chaos?.uid && (
              <span className="experiment-id">uid: {exp.chaos.uid}</span>
            )}
          </p>
        </div>
        <div className={`experiment-phase-badge ${phaseClass(exp.phase)}`}>
          {PHASE_LABELS[exp.phase ?? ""] ?? exp.phase}
        </div>
      </div>

      <div className="cards experiment-cards">
        <div className={`card card--metric-tooltip${steadyTpsValue == null ? " muted" : ""}`}>
          <div className="label">稳态 TPS</div>
          <div className="value">{steadyTpsDisplay}</div>
          <div className="sub">{steadyTpsSub}</div>
          <div className="card-tooltip" role="tooltip">
            {limitTps != null
              ? `限制 TPS（governor.targetTps）=${formatMetricFixed1(limitTps)}：发压端目标上限。` +
                `预期稳态 ≈ 该限速值（rate-limited）。` +
                `卡片大字是 STEADY 阶段实测采样基线，用于 RTO 判定（recoveryTpmRatio × 实测），` +
                `可低于限速（并发不足、库延时或采样偏早）。`
              : `未启用限速时，预期稳态为客户端满速；` +
                `卡片大字是 STEADY 阶段实测采样基线，用于 RTO 判定。`}
          </div>
        </div>
        <MetricTooltipCard
          label={specs.rto.title}
          value={report && report.rto_ms >= 0 ? formatDuration(report.rto_ms) : "—"}
          short={specs.rto.short}
          detail={specs.rto.detail}
          className={report && report.rto_ms >= 0 ? "" : "muted"}
        />
        <MetricTooltipCard
          label={rpoReqSpec.title}
          value={formatMetric(report?.rpo_requests ?? 0)}
          short={rpoReqSpec.short}
          detail={rpoReqSpec.detail}
        />
        <MetricTooltipCard
          label={rpoDataSpec.title}
          value={formatMetric(report?.rpo_data_rows ?? 0)}
          short={rpoDataSpec.short}
          detail={rpoDataSpec.detail}
        />
        <MetricTooltipCard
          label={specs.consistency.title}
          value={
            verifyState === true ? "通过" : verifyState === false ? "失败" : "—"
          }
          short={
            verifyState == null
              ? "验证未开始"
              : exp.verify?.message ?? report?.verify_message ?? specs.consistency.short
          }
          detail={specs.consistency.detail}
          className={
            verifyState === false ? "error" : verifyState === true ? "ok" : "muted"
          }
        />
      </div>

      {exp.chaos?.command && (
        <div className="info-banner experiment-chaos-cmd">
          <strong>ChaosBlade:</strong> <code>{exp.chaos.command}</code>
          {exp.chaos.target_host && <span> @ {exp.chaos.target_host}</span>}
          {exp.chaos.destroyed && <span className="experiment-tag">已销毁</span>}
        </div>
      )}

      <div className="section-heading-inline">
        <h2 className="section-inline-title">实验 TPS 时间线</h2>
        <span className="section-inline-hint">发压端 SQL 见「概览」页</span>
      </div>

      <div className="experiment-layout experiment-layout--chart-focus">
        <div className="chart-panel experiment-chart-panel">
          <h2>TPS 曲线 + 实验事件</h2>
          <p className="chart-hint experiment-chart-legend">
            <span className="experiment-legend-item experiment-legend-item--phase">
              蓝色虚线 + 标签：阶段切换（已创建 / 预热 / 稳态等）
            </span>
            <span className="experiment-legend-item experiment-legend-item--fault">
              红色虚线 + 标签：故障注入 / 恢复
            </span>
            （完整阶段消息见右侧时间线；稳态 TPS 见上方指标卡）
          </p>
          {tpsData.length > 0 ? (
            <ExperimentTimelineChart
              data={tpsData}
              markers={markers}
              formatTime={formatChartTime}
              timeWindow={chartWindow}
            />
          ) : (
            <div className="info-banner">等待 TPS 时序数据…</div>
          )}
        </div>

        <div className="experiment-timeline-panel">
          <h2>实验时间线</h2>
          <ul className="experiment-timeline-list">
            {timeline.map((event, idx) => (
              <li
                key={`${event.ts}-${event.phase}-${idx}`}
                className={`timeline-item ${phaseClass(event.phase)}`}
              >
                <div className="timeline-time">{formatClock(event.ts)}</div>
                <div className="timeline-phase">
                  {PHASE_LABELS[event.phase] ?? event.phase}
                </div>
                <div className="timeline-message">{event.message}</div>
              </li>
            ))}
          </ul>
          {terminal && exp.failure_reason && (
            <div className="error-banner">{exp.failure_reason}</div>
          )}
        </div>
      </div>

      {exp.verify?.insert_audits && exp.verify.insert_audits.length > 0 ? (
        <div className="chart-panel chart-panel--table">
          <h2>Insert HA 对账</h2>
          <table className="latency-table">
            <thead>
              <tr>
                <th>表</th>
                <th>Baseline</th>
                <th>记账 INSERT</th>
                <th>期望行数</th>
                <th>实际 Post</th>
                <th>Δ</th>
              </tr>
            </thead>
            <tbody>
              {exp.verify.insert_audits.map((row) => (
                <tr key={row.table}>
                  <td>{row.table}</td>
                  <td>{row.baseline_rows}</td>
                  <td>{row.accounted_inserts}</td>
                  <td>{row.expected_rows}</td>
                  <td>{row.post_rows}</td>
                  <td style={{ color: row.delta !== 0 ? "#ea4335" : "#34a853" }}>
                    {formatMetric(row.delta)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : (
        exp.verify?.diffs &&
        exp.verify.diffs.length > 0 && (
          <div className="chart-panel chart-panel--table">
            <h2>快照 Diff</h2>
            <table className="latency-table">
              <thead>
                <tr>
                  <th>表</th>
                  <th>Baseline</th>
                  <th>Post</th>
                  <th>Δ</th>
                </tr>
              </thead>
              <tbody>
                {exp.verify.diffs.map((row) => (
                  <tr key={row.table}>
                    <td>{row.table}</td>
                    <td>{row.baseline_rows}</td>
                    <td>{row.post_rows}</td>
                    <td style={{ color: row.delta !== 0 ? "#ea4335" : "#34a853" }}>
                    {formatMetric(row.delta)}
                  </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )
      )}
    </>
  );
}
