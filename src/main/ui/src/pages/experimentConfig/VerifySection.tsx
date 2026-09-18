import React from "react";
import { ExperimentForm, ExperimentUpdate } from "./types";

interface VerifySectionProps {
  exp: ExperimentForm;
  update: ExperimentUpdate;
}

export function VerifySection({ exp, update }: VerifySectionProps) {
  return (
    <section className="config-section">
      <h2>验证与 HA 指标</h2>
      <p className="config-hint">
        RTO：故障注入 → 业务恢复时长（需启用 chaos）。RPO/一致性：依赖下方快照与验证；纯 insert
        Sysbench 需同时开启快照表名（如 sbtest1–4）与 mix.insert=100。
      </p>
      <label className="config-field config-field--check">
        <input
          type="checkbox"
          checked={exp.snapshot.enabled}
          onChange={(e) => update({ snapshot: { enabled: e.target.checked } })}
        />
        <span>采集表行数快照（RPO 数据行差 / insert HA 对账）</span>
      </label>
      <label className="config-field config-field--check">
        <input
          type="checkbox"
          checked={exp.verify.enabled}
          onChange={(e) => update({ verify: { ...exp.verify, enabled: e.target.checked } })}
        />
        <span>一致性验证（实验页可点击指标卡查看计算规格）</span>
      </label>
      <label className="config-field">
        <span>maxRowDelta（快照行数容差，0=严格一致）</span>
        <input
          type="number"
          min={0}
          value={exp.verify.maxRowDelta ?? 0}
          onChange={(e) =>
            update({ verify: { ...exp.verify, maxRowDelta: Number(e.target.value) } })
          }
        />
      </label>
      <label className="config-field">
        <span>maxRpoRequests（成功事务落差容差，-1=不强制）</span>
        <input
          type="number"
          min={-1}
          value={exp.verify.maxRpoRequests ?? -1}
          onChange={(e) =>
            update({
              verify: { ...exp.verify, maxRpoRequests: Number(e.target.value) },
            })
          }
        />
      </label>
      <label className="config-field config-field--check">
        <input
          type="checkbox"
          checked={!!exp.verify.accountingHa}
          onChange={(e) =>
            update({ verify: { ...exp.verify, accountingHa: e.target.checked } })
          }
        />
        <span>强制 accounting HA（post ≈ baseline + 记账；TSBS/insert-only 默认已启用）</span>
      </label>
    </section>
  );
}
