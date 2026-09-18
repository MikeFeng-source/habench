import React, { useEffect, useState } from "react";
import {
  ChaosScenarioOption,
  ExperimentStartRequest,
  fetchChaosScenarios,
  fetchExperimentStatus,
  startExperiment,
} from "../api";
import { DEFAULT_EXPERIMENT, DEFAULT_SYSBENCH, DEFAULT_TSBS } from "../experiment/defaults";
import {
  getSysbenchRecreateSchemaPref,
  getTpccPrepareSchemaPref,
  getTsbsGenerateDataPref,
  setSysbenchRecreateSchemaPref,
  setTpccPrepareSchemaPref,
  setTsbsGenerateDataPref,
} from "../loadPreferences";
import { BasicInfoSection } from "./experimentConfig/BasicInfoSection";
import { ChaosSection } from "./experimentConfig/ChaosSection";
import { ConnectionsSection } from "./experimentConfig/ConnectionsSection";
import { DriverSection } from "./experimentConfig/DriverSection";
import { GovernorSection } from "./experimentConfig/GovernorSection";
import { PhasesSection } from "./experimentConfig/PhasesSection";
import { VerifySection } from "./experimentConfig/VerifySection";
import { deepClone } from "./experimentConfig/types";

function applyLoadPrefs(form: ExperimentStartRequest): ExperimentStartRequest {
  const next = deepClone(form);
  const d = next.experiment.driver;
  if (d.type === "tpcc") {
    d.prepareSchema = getTpccPrepareSchemaPref(!!d.prepareSchema);
  }
  if (d.type === "sysbench") {
    d.sysbench = {
      ...DEFAULT_SYSBENCH,
      ...(d.sysbench ?? {}),
      recreateSchema: getSysbenchRecreateSchemaPref(!!d.sysbench?.recreateSchema),
    };
  }
  if (d.type === "tsbs") {
    d.tsbs = {
      ...DEFAULT_TSBS,
      ...(d.tsbs ?? {}),
      generateData: getTsbsGenerateDataPref(d.tsbs?.generateData !== false),
    };
  }
  return next;
}

interface ExperimentConfigPageProps {
  onStarted: () => void;
}

export default function ExperimentConfigPage({ onStarted }: ExperimentConfigPageProps) {
  const [form, setForm] = useState<ExperimentStartRequest>(() =>
    applyLoadPrefs(deepClone(DEFAULT_EXPERIMENT)),
  );
  const [scenarios, setScenarios] = useState<ChaosScenarioOption[]>([]);
  const [dockerScenarios, setDockerScenarios] = useState<ChaosScenarioOption[]>([]);
  const [modes, setModes] = useState<string[]>(["noop", "command", "chaosblade", "docker"]);
  const [running, setRunning] = useState(false);
  const [standaloneUi, setStandaloneUi] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  useEffect(() => {
    fetchChaosScenarios()
      .then((data) => {
        setScenarios(data.scenarios);
        setDockerScenarios(data.docker_scenarios ?? []);
        setModes(data.modes);
      })
      .catch(() => {
        /* use defaults when API unavailable */
      });
    const refreshStatus = () => {
      fetchExperimentStatus()
        .then((s) => {
          setRunning(s.running);
          setStandaloneUi(Boolean(s.standalone_ui));
        })
        .catch(() => setStandaloneUi(false));
    };
    refreshStatus();
    const id = setInterval(refreshStatus, 3000);
    return () => clearInterval(id);
  }, []);

  const exp = form.experiment;

  const update = (patch: Partial<ExperimentStartRequest["experiment"]>) => {
    const next = { ...exp, ...patch };
    if (patch.driver) {
      if (patch.driver.prepareSchema !== undefined) {
        setTpccPrepareSchemaPref(!!patch.driver.prepareSchema);
      }
      if (patch.driver.sysbench?.recreateSchema !== undefined) {
        setSysbenchRecreateSchemaPref(!!patch.driver.sysbench.recreateSchema);
      }
      if (patch.driver.tsbs?.generateData !== undefined) {
        setTsbsGenerateDataPref(!!patch.driver.tsbs.generateData);
      }
      // Switching driver type: apply prefs for the new type
      if (patch.driver.type === "tpcc" && patch.driver.prepareSchema === undefined) {
        next.driver = {
          ...next.driver,
          prepareSchema: getTpccPrepareSchemaPref(!!next.driver.prepareSchema),
        };
      }
      if (patch.driver.type === "sysbench" && next.driver.sysbench) {
        next.driver = {
          ...next.driver,
          sysbench: {
            ...next.driver.sysbench,
            recreateSchema:
              patch.driver.sysbench?.recreateSchema ??
              getSysbenchRecreateSchemaPref(!!next.driver.sysbench.recreateSchema),
          },
        };
      }
      if (patch.driver.type === "tsbs" && next.driver.tsbs) {
        next.driver = {
          ...next.driver,
          tsbs: {
            ...next.driver.tsbs,
            generateData:
              patch.driver.tsbs?.generateData ??
              getTsbsGenerateDataPref(next.driver.tsbs.generateData !== false),
          },
        };
      }
    }
    setForm({ experiment: next });
  };

  const handleStart = async () => {
    setSubmitting(true);
    setError(null);
    setMessage(null);
    try {
      const payload = deepClone(form);
      if (!payload.experiment.chaos.enabled) {
        payload.experiment.chaos.mode = "noop";
      }
      const result = await startExperiment(payload);
      if (!result.started) {
        setError(
          result.preflight_failures?.length
            ? result.preflight_failures.map((line, i) => `${i + 1}. ${line}`).join("\n")
            : result.error ?? "failed to start experiment",
        );
        return;
      }
      setMessage(`实验「${result.name}」已启动，正在跳转到时间线…`);
      setRunning(true);
      setTimeout(onStarted, 600);
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="experiment-config">
      {!standaloneUi && (
        <div className="info-banner">
          一键启动需要先运行独立 UI 服务：
          <code> ./runUIServer.sh </code>
          （或 <code>Habench --serve</code>）。请使用本项目的实验配置 UI / CLI 发起实验。
        </div>
      )}

      {running && (
        <div className="info-banner">
          已有实验在运行中。可前往「HA 实验」查看时间线；完成前无法启动新实验。
        </div>
      )}

      {error && <div className="error-banner">{error}</div>}
      {message && <div className="info-banner">{message}</div>}

      <div className="config-sections">
        <BasicInfoSection exp={exp} update={update} />
        <DriverSection exp={exp} update={update} />
        <ConnectionsSection exp={exp} update={update} />
        <GovernorSection exp={exp} update={update} />
        <PhasesSection exp={exp} update={update} />
        <ChaosSection
          exp={exp}
          update={update}
          modes={modes}
          scenarios={scenarios}
          dockerScenarios={dockerScenarios}
        />
        <VerifySection exp={exp} update={update} />
      </div>

      <div className="config-actions">
        <button
          type="button"
          className="btn-primary"
          disabled={submitting || running || !standaloneUi}
          onClick={handleStart}
        >
          {submitting ? "启动中…" : "一键启动实验"}
        </button>
        <button
          type="button"
          className="btn-secondary"
          onClick={() => setForm(applyLoadPrefs(deepClone(DEFAULT_EXPERIMENT)))}
        >
          重置默认值
        </button>
      </div>
    </div>
  );
}
