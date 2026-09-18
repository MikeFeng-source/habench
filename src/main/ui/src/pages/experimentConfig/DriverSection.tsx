import React from "react";
import { DEFAULT_SYSBENCH, DEFAULT_TSBS } from "../../experiment/defaults";
import { ExperimentForm, ExperimentUpdate } from "./types";

interface DriverSectionProps {
  exp: ExperimentForm;
  update: ExperimentUpdate;
}

export function DriverSection({ exp, update }: DriverSectionProps) {
  return (
    <section className="config-section">
      <h2>发压驱动</h2>
      <label className="config-field">
        <span>驱动类型</span>
        <select
          value={exp.driver.type}
          onChange={(e) => {
            const type = e.target.value;
            if (type === "sysbench") {
              update({
                driver: {
                  ...exp.driver,
                  type,
                  sysbench: exp.driver.sysbench ?? { ...DEFAULT_SYSBENCH },
                },
              });
            } else if (type === "tsbs") {
              update({
                driver: {
                  ...exp.driver,
                  type,
                  propertiesFile: exp.driver.propertiesFile ?? "props.postgresql.local",
                  tsbs: { ...DEFAULT_TSBS, ...(exp.driver.tsbs ?? {}) },
                },
              });
            } else {
              update({ driver: { ...exp.driver, type } });
            }
          }}
        >
          <option value="tpcc">TPC-C (tpcc)</option>
          <option value="sysbench">Sysbench-like JDBC (sysbench)</option>
          <option value="tsbs">TSBS 时序基准 (tsbs)</option>
        </select>
      </label>
      {(exp.driver.type === "tpcc" || exp.driver.type === "tsbs") && (
        <label className="config-field">
          <span>属性文件</span>
          <input
            value={
              exp.driver.propertiesFile ??
              (exp.driver.type === "tsbs" ? "props.postgresql.local" : "props.postgresql.local")
            }
            onChange={(e) =>
              update({ driver: { ...exp.driver, propertiesFile: e.target.value } })
            }
            placeholder="props.postgresql.local"
          />
        </label>
      )}
      {exp.driver.type === "tpcc" && (
        <label className="config-field checkbox">
          <input
            type="checkbox"
            checked={!!exp.driver.prepareSchema}
            onChange={(e) =>
              update({ driver: { ...exp.driver, prepareSchema: e.target.checked } })
            }
          />
          <span>自动建库装数（bmsql_warehouse 为空时；与「TPC-C」页「初始数据加载」同步）</span>
        </label>
      )}
      {exp.driver.type === "sysbench" && <SysbenchFields exp={exp} update={update} />}
      {exp.driver.type === "tsbs" && <TsbsFields exp={exp} update={update} />}
    </section>
  );
}

function SysbenchFields({ exp, update }: DriverSectionProps) {
  const patchSysbench = (patch: Record<string, number | string | boolean>) => {
    update({
      driver: {
        ...exp.driver,
        sysbench: {
          ...(exp.driver.sysbench ?? { ...DEFAULT_SYSBENCH, threads: 8 }),
          ...patch,
        },
      },
    });
  };

  return (
    <>
      <div className="config-row config-row--3">
        <label className="config-field">
          <span>表数量</span>
          <input
            type="number"
            value={exp.driver.sysbench?.tables ?? 4}
            onChange={(e) => patchSysbench({ tables: Number(e.target.value) })}
          />
        </label>
        <label className="config-field">
          <span>每表行数</span>
          <input
            type="number"
            value={exp.driver.sysbench?.tableSize ?? 10000}
            onChange={(e) => patchSysbench({ tableSize: Number(e.target.value) })}
          />
        </label>
        <label className="config-field">
          <span>并发线程</span>
          <input
            type="number"
            value={exp.driver.sysbench?.threads ?? 8}
            onChange={(e) => patchSysbench({ threads: Number(e.target.value) })}
          />
        </label>
      </div>
      <p className="config-hint">
        自动建表 sbtest1..N 并灌数；混合场景含 point/range/update/delete/insert（类 sysbench
        OLTP）。
      </p>
    </>
  );
}

function TsbsFields({ exp, update }: DriverSectionProps) {
  const patchTsbs = (patch: Record<string, string | number | boolean>) => {
    update({
      driver: {
        ...exp.driver,
        tsbs: {
          ...(exp.driver.tsbs ?? DEFAULT_TSBS),
          ...patch,
        },
      },
    });
  };

  return (
    <>
      <div className="config-row config-row--3">
        <label className="config-field">
          <span>Target</span>
          <input
            value={exp.driver.tsbs?.target ?? "postgresql"}
            onChange={(e) => patchTsbs({ target: e.target.value })}
          />
        </label>
        <label className="config-field">
          <span>Use case</span>
          <input
            value={exp.driver.tsbs?.useCase ?? "cpu-only"}
            onChange={(e) => patchTsbs({ useCase: e.target.value })}
          />
        </label>
        <label className="config-field">
          <span>Scale</span>
          <input
            type="number"
            value={exp.driver.tsbs?.scale ?? 100}
            onChange={(e) => patchTsbs({ scale: Number(e.target.value) })}
          />
        </label>
      </div>
      <div className="config-row config-row--3">
        <label className="config-field">
          <span>Workers</span>
          <input
            type="number"
            value={exp.driver.tsbs?.workers ?? 4}
            onChange={(e) => patchTsbs({ workers: Number(e.target.value) })}
          />
        </label>
        <label className="config-field">
          <span>Batch size</span>
          <input
            type="number"
            value={exp.driver.tsbs?.batchSize ?? 1000}
            onChange={(e) => patchTsbs({ batchSize: Number(e.target.value) })}
          />
        </label>
        <label className="config-field">
          <span>DB 名</span>
          <input
            value={exp.driver.tsbs?.dbName ?? "benchmark"}
            onChange={(e) => patchTsbs({ dbName: e.target.value })}
          />
        </label>
      </div>
      <p className="config-hint">
        PREPARING 阶段 Java 内建生成 cpu-only 数据；LOADING 阶段 JDBC 写入
        （默认 postgresql；可选 TDengine / kaiwudb2.0）。示例见
        profiles/experiment-tsbs-local.example.yaml、
        experiment-tsbs-tdengine-local.example.yaml；厂商样例见 profiles/vendor/。
      </p>
    </>
  );
}
