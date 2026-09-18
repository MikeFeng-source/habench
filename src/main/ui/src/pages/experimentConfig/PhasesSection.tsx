import React from "react";
import { ExperimentForm, ExperimentUpdate } from "./types";

interface PhasesSectionProps {
  exp: ExperimentForm;
  update: ExperimentUpdate;
}

export function PhasesSection({ exp, update }: PhasesSectionProps) {
  return (
    <section className="config-section">
      <h2>阶段时长（秒）</h2>
      <div className="config-row config-row--3">
        <label className="config-field">
          <span>预热</span>
          <input
            type="number"
            value={exp.phases.warmingUpSec}
            onChange={(e) =>
              update({ phases: { ...exp.phases, warmingUpSec: Number(e.target.value) } })
            }
          />
        </label>
        <label className="config-field">
          <span>稳态基线</span>
          <input
            type="number"
            value={exp.phases.steadySec}
            onChange={(e) =>
              update({ phases: { ...exp.phases, steadySec: Number(e.target.value) } })
            }
          />
        </label>
        <label className="config-field">
          <span>恢复后稳态</span>
          <input
            type="number"
            value={exp.phases.postSteadySec}
            onChange={(e) =>
              update({ phases: { ...exp.phases, postSteadySec: Number(e.target.value) } })
            }
          />
        </label>
      </div>
      <div className="config-row config-row--2">
        <label className="config-field">
          <span>恢复超时（秒）</span>
          <input
            type="number"
            value={exp.phases.recoveryTimeoutSec}
            onChange={(e) =>
              update({ phases: { ...exp.phases, recoveryTimeoutSec: Number(e.target.value) } })
            }
          />
        </label>
        <label className="config-field">
          <span>稳态 TPS 采样窗（秒）</span>
          <input
            type="number"
            min={0}
            value={exp.phases.steadyTpsSampleSec ?? 20}
            onChange={(e) =>
              update({ phases: { ...exp.phases, steadyTpsSampleSec: Number(e.target.value) } })
            }
          />
        </label>
      </div>
      <div className="config-row config-row--2">
        <label className="config-field config-field--check">
          <span>故障前排空发压</span>
          <input
            type="checkbox"
            checked={Boolean(exp.phases.quiesceBeforeFault)}
            onChange={(e) =>
              update({ phases: { ...exp.phases, quiesceBeforeFault: e.target.checked } })
            }
          />
        </label>
        <label className="config-field">
          <span>排空超时（秒）</span>
          <input
            type="number"
            min={1}
            disabled={!exp.phases.quiesceBeforeFault}
            value={exp.phases.quiesceDrainSec ?? 10}
            onChange={(e) =>
              update({ phases: { ...exp.phases, quiesceDrainSec: Number(e.target.value) } })
            }
          />
        </label>
      </div>
      <p className="config-hint">
        默认不排空：故障注入前后持续发压，仅连到死节点的 worker 自行重连。勾选「故障前排空」则 inject
        前暂停全体并排空，resume 时全员重连（TPS 会短暂归 0）。开始/结束账务快照仍会单独排空。
        稳态 TPS 按采样窗每 2s 取平均（默认 20s）；设 0 则单点采样。
      </p>
    </section>
  );
}
