import React from "react";
import { ExperimentForm, ExperimentUpdate } from "./types";

interface GovernorSectionProps {
  exp: ExperimentForm;
  update: ExperimentUpdate;
}

export function GovernorSection({ exp, update }: GovernorSectionProps) {
  const driverType = exp.driver?.type ?? "tpcc";
  const isSysbenchOrTsbs = driverType === "sysbench" || driverType === "tsbs";
  const rateLimited = exp.governor.enabled && exp.governor.targetTps > 0;
  const targetLabel =
    driverType === "tsbs" ? "目标行速 (rows/s)" : "目标 TPS";

  return (
    <section className="config-section">
      <h2>测试类型 / Governor</h2>
      {isSysbenchOrTsbs ? (
        <>
          <label className="config-field config-field--check">
            <input
              type="checkbox"
              checked={rateLimited}
              onChange={(e) => {
                if (e.target.checked) {
                  update({
                    governor: {
                      ...exp.governor,
                      enabled: true,
                      targetTps: exp.governor.targetTps > 0 ? exp.governor.targetTps : 200,
                    },
                  });
                } else {
                  update({
                    governor: {
                      ...exp.governor,
                      enabled: false,
                      targetTps: 0,
                    },
                  });
                }
              }}
            />
            <span>稳态测试（限速）：固定目标吞吐，侧重稳定性 / 一致性 / HA</span>
          </label>
          {rateLimited && (
            <div className="config-row">
              <label className="config-field">
                <span>{targetLabel}</span>
                <input
                  type="number"
                  min={1}
                  value={exp.governor.targetTps}
                  onChange={(e) =>
                    update({
                      governor: {
                        ...exp.governor,
                        enabled: true,
                        targetTps: Number(e.target.value),
                      },
                    })
                  }
                />
              </label>
            </div>
          )}
          {!rateLimited && (
            <p className="config-hint">
              当前为<strong>压力测试</strong>：不限速，按固定连接（threads / workers）满速发压，侧重极限性能。
            </p>
          )}
        </>
      ) : (
        <>
          <label className="config-field config-field--check">
            <input
              type="checkbox"
              checked={exp.governor.enabled}
              onChange={(e) => {
                if (e.target.checked) {
                  update({
                    governor: {
                      ...exp.governor,
                      enabled: true,
                      nopmLimitPerWarehouse:
                        exp.governor.nopmLimitPerWarehouse > 0
                          ? exp.governor.nopmLimitPerWarehouse
                          : 12.86,
                    },
                  });
                } else {
                  // 压力测试：关闭调速，不施加 12.86 tpmC/W
                  update({
                    governor: {
                      ...exp.governor,
                      enabled: false,
                      targetTps: 0,
                      nopmLimitPerWarehouse: 0,
                    },
                  });
                }
              }}
            />
            <span>稳态测试（启用平滑调速 / NOPM·tpmC 约束）</span>
          </label>
          {!exp.governor.enabled && (
            <p className="config-hint">
              当前为<strong>压力测试</strong>：无 12.86 tpmC/W 限制，按发压端能力满速运行；报告仍统计实际 tpmC。
            </p>
          )}
          {exp.governor.enabled && (
            <div className="config-row">
              <label className="config-field">
                <span>目标 TPS (0=仅 NOPM/tpmC)</span>
                <input
                  type="number"
                  value={exp.governor.targetTps}
                  onChange={(e) =>
                    update({ governor: { ...exp.governor, targetTps: Number(e.target.value) } })
                  }
                />
              </label>
              <label className="config-field">
                <span>NOPM/tpmC 上限 / Warehouse（公平使用 12.86）</span>
                <input
                  type="number"
                  step="0.01"
                  min={0}
                  value={exp.governor.nopmLimitPerWarehouse}
                  onChange={(e) =>
                    update({
                      governor: { ...exp.governor, nopmLimitPerWarehouse: Number(e.target.value) },
                    })
                  }
                />
              </label>
            </div>
          )}
        </>
      )}
    </section>
  );
}
