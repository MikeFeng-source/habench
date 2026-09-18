import React from "react";
import { ChaosScenarioOption } from "../../api";
import { ExperimentForm, ExperimentUpdate } from "./types";

interface ChaosSectionProps {
  exp: ExperimentForm;
  update: ExperimentUpdate;
  modes: string[];
  scenarios: ChaosScenarioOption[];
  dockerScenarios: ChaosScenarioOption[];
}

export function ChaosSection({
  exp,
  update,
  modes,
  scenarios,
  dockerScenarios,
}: ChaosSectionProps) {
  return (
    <section className="config-section">
      <h2>故障注入</h2>
      <label className="config-field config-field--check">
        <input
          type="checkbox"
          checked={exp.chaos.enabled}
          onChange={(e) => update({ chaos: { ...exp.chaos, enabled: e.target.checked } })}
        />
        <span>启用故障注入</span>
      </label>
      {exp.chaos.enabled && (
        <>
          <label className="config-field">
            <span>模式</span>
            <select
              value={exp.chaos.mode}
              onChange={(e) => update({ chaos: { ...exp.chaos, mode: e.target.value } })}
            >
              {modes.map((m) => (
                <option key={m} value={m}>
                  {m}
                </option>
              ))}
            </select>
          </label>
          {exp.chaos.mode === "chaosblade" && (
            <ChaosBladeFields exp={exp} update={update} scenarios={scenarios} />
          )}
          {exp.chaos.mode === "command" && (
            <label className="config-field">
              <span>Shell 命令</span>
              <input
                value={exp.chaos.command ?? ""}
                onChange={(e) => update({ chaos: { ...exp.chaos, command: e.target.value } })}
                placeholder="kill -9 $(pidof postgres)"
              />
            </label>
          )}
          {exp.chaos.mode === "docker" && (
            <DockerChaosFields
              exp={exp}
              update={update}
              dockerScenarios={dockerScenarios}
            />
          )}
        </>
      )}
    </section>
  );
}

function ChaosBladeFields({
  exp,
  update,
  scenarios,
}: {
  exp: ExperimentForm;
  update: ExperimentUpdate;
  scenarios: ChaosScenarioOption[];
}) {
  return (
    <>
      <label className="config-field">
        <span>场景</span>
        <select
          value={exp.chaos.scenario}
          onChange={(e) => update({ chaos: { ...exp.chaos, scenario: e.target.value } })}
        >
          {scenarios.map((s) => (
            <option key={s.id} value={s.id}>
              {s.label}
            </option>
          ))}
        </select>
      </label>
      <div className="config-row">
        <label className="config-field">
          <span>ChaosBlade 目标</span>
          <select
            value={exp.chaos.bladeTarget ?? "local"}
            onChange={(e) => update({ chaos: { ...exp.chaos, bladeTarget: e.target.value } })}
          >
            <option value="local">local（本机 blade）</option>
            <option value="remote">remote（SSH 远程 blade）</option>
          </select>
        </label>
        <label className="config-field">
          <span>blade 路径</span>
          <input
            value={exp.chaos.bladePath ?? "auto"}
            placeholder="auto（自动发现）或绝对路径"
            onChange={(e) => update({ chaos: { ...exp.chaos, bladePath: e.target.value } })}
          />
        </label>
      </div>
      <div className="config-row">
        <label className="config-field">
          <span>进程 PID（可多个，逗号分隔）</span>
          <input
            value={exp.chaos.processId ?? ""}
            onChange={(e) => update({ chaos: { ...exp.chaos, processId: e.target.value } })}
            placeholder="单个 PID；多节点请用 YAML bladeTargets"
          />
        </label>
        <label className="config-field">
          <span>进程名（无 PID 时使用）</span>
          <input
            value={exp.chaos.processName ?? ""}
            onChange={(e) => update({ chaos: { ...exp.chaos, processName: e.target.value } })}
            placeholder="db 进程名，如 postgres / mysqld"
          />
        </label>
      </div>
      <div className="config-row config-row--3">
        <label className="config-field">
          <span>循环间隔 n（秒）</span>
          <input
            type="number"
            min={0}
            value={exp.chaos.cycleIntervalSec ?? 0}
            onChange={(e) =>
              update({
                chaos: { ...exp.chaos, cycleIntervalSec: Number(e.target.value) },
              })
            }
            placeholder="0=单次注入"
          />
        </label>
        <label className="config-field">
          <span>故障保持（秒）</span>
          <input
            type="number"
            min={0}
            value={exp.chaos.faultDurationSec ?? 0}
            onChange={(e) =>
              update({
                chaos: { ...exp.chaos, faultDurationSec: Number(e.target.value) },
              })
            }
            placeholder="0=同循环间隔"
          />
        </label>
        <label className="config-field">
          <span>最大轮次</span>
          <input
            type="number"
            min={0}
            value={exp.chaos.cycleCount ?? 0}
            onChange={(e) =>
              update({ chaos: { ...exp.chaos, cycleCount: Number(e.target.value) } })
            }
            placeholder="0=直到负载结束"
          />
        </label>
      </div>
      <div className="config-row">
        <label className="config-field">
          <span>恢复命令</span>
          <input
            value={exp.chaos.recoverCommand ?? ""}
            onChange={(e) =>
              update({ chaos: { ...exp.chaos, recoverCommand: e.target.value } })
            }
            placeholder="kill 场景需填，如 systemctl start postgresql"
          />
        </label>
      </div>
      <p className="config-hint">
        多机候选：在 YAML 中配置 chaos.bladeTargets（每项 targetHost + processId/processIds）。
        循环时：等待 cycleIntervalSec → 注入 → 保持 faultDurationSec（默认=间隔）→ 拉起 → 再等待间隔。
        kill 类场景需配置 recoverCommand；network/process-stop 等可 blade destroy 恢复。
        示例见 profiles/experiment-sysbench-chaosblade-multi-remote.example.yaml
      </p>
      {(exp.chaos.bladeTarget ?? "local") === "remote" && (
        <div className="config-row">
          <label className="config-field">
            <span>目标主机</span>
            <input
              value={exp.chaos.targetHost ?? ""}
              onChange={(e) => update({ chaos: { ...exp.chaos, targetHost: e.target.value } })}
              placeholder="10.110.105.206"
            />
          </label>
          <label className="config-field">
            <span>SSH 用户</span>
            <input
              value={exp.chaos.sshUser ?? "root"}
              onChange={(e) => update({ chaos: { ...exp.chaos, sshUser: e.target.value } })}
            />
          </label>
          <label className="config-field">
            <span>SSH 端口</span>
            <input
              type="number"
              value={exp.chaos.sshPort ?? 22}
              onChange={(e) =>
                update({ chaos: { ...exp.chaos, sshPort: Number(e.target.value) } })
              }
            />
          </label>
        </div>
      )}
      <div className="config-row">
        <label className="config-field">
          <span>网卡</span>
          <input
            value={exp.chaos.networkInterface ?? "eth0"}
            onChange={(e) =>
              update({ chaos: { ...exp.chaos, networkInterface: e.target.value } })
            }
          />
        </label>
        <label className="config-field">
          <span>本地端口</span>
          <input
            value={exp.chaos.localPort ?? ""}
            onChange={(e) => update({ chaos: { ...exp.chaos, localPort: e.target.value } })}
          />
        </label>
      </div>
    </>
  );
}

function DockerChaosFields({
  exp,
  update,
  dockerScenarios,
}: {
  exp: ExperimentForm;
  update: ExperimentUpdate;
  dockerScenarios: ChaosScenarioOption[];
}) {
  const options =
    dockerScenarios.length > 0
      ? dockerScenarios
      : [
          { id: "docker-stop-container", label: "停止容器", reversible: true },
          { id: "docker-kill-container", label: "杀死容器", reversible: false },
          { id: "docker-pause-container", label: "暂停容器", reversible: true },
          { id: "docker-network-disconnect", label: "断开网络", reversible: true },
        ];

  return (
    <>
      <label className="config-field">
        <span>Docker 场景</span>
        <select
          value={exp.chaos.scenario}
          onChange={(e) => update({ chaos: { ...exp.chaos, scenario: e.target.value } })}
        >
          {options.map((s) => (
            <option key={s.id} value={s.id}>
              {s.label}
            </option>
          ))}
        </select>
      </label>
      <div className="config-row">
        <label className="config-field">
          <span>目标容器</span>
          <input
            value={exp.chaos.targetContainer ?? "habench-db-node1"}
            onChange={(e) =>
              update({ chaos: { ...exp.chaos, targetContainer: e.target.value } })
            }
          />
        </label>
        <label className="config-field">
          <span>SQL 起始端口</span>
          <input
            type="number"
            value={exp.chaos.sqlPortBase ?? 5432}
            onChange={(e) =>
              update({ chaos: { ...exp.chaos, sqlPortBase: Number(e.target.value) } })
            }
          />
        </label>
      </div>
      <label className="config-field">
        <span>Compose 文件</span>
        <input
          value={
            exp.chaos.dockerComposeFile ?? "deploy/docker/docker-compose.sample-3node.yml"
          }
          onChange={(e) =>
            update({ chaos: { ...exp.chaos, dockerComposeFile: e.target.value } })
          }
        />
      </label>
      <label className="config-field config-field--check">
        <input
          type="checkbox"
          checked={exp.chaos.autoStartCluster ?? true}
          onChange={(e) =>
            update({ chaos: { ...exp.chaos, autoStartCluster: e.target.checked } })
          }
        />
        <span>实验前自动 docker compose 启动 3 节点</span>
      </label>
      <label className="config-field config-field--check">
        <input
          type="checkbox"
          checked={exp.chaos.autoRecoverContainer ?? true}
          onChange={(e) =>
            update({ chaos: { ...exp.chaos, autoRecoverContainer: e.target.checked } })
          }
        />
        <span>恢复后自动 docker start/unpause 目标容器</span>
      </label>
    </>
  );
}
