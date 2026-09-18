import React from "react";
import { ExperimentForm, ExperimentUpdate } from "./types";

interface BasicInfoSectionProps {
  exp: ExperimentForm;
  update: ExperimentUpdate;
}

export function BasicInfoSection({ exp, update }: BasicInfoSectionProps) {
  return (
    <section className="config-section">
      <h2>基本信息</h2>
      <label className="config-field">
        <span>实验名称</span>
        <input
          value={exp.name}
          onChange={(e) => update({ name: e.target.value })}
          placeholder="tpcc-ha-test"
        />
      </label>
    </section>
  );
}
