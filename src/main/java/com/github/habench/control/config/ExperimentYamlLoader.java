/*
 * Copyright 2026 habench Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.github.habench.control.config;

import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.Constructor;

import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.control.experiment.ExperimentDocument;

public final class ExperimentYamlLoader {
  private ExperimentYamlLoader() {}

  public static ExperimentConfig load(String path) throws Exception {
    try (InputStream in = new FileInputStream(path);
        Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
      LoaderOptions options = new LoaderOptions();
      Yaml yaml = new Yaml(new Constructor(ExperimentDocument.class, options));
      ExperimentDocument doc = yaml.load(reader);
      if (doc == null || doc.getExperiment() == null) {
        throw new IllegalArgumentException("experiment section is required in " + path);
      }
      ExperimentConfig config = doc.getExperiment();
      if (config.getDriver() == null) {
        throw new IllegalArgumentException("experiment.driver is required");
      }
      if (config.getGovernor() == null) {
        config.setGovernor(new com.github.habench.control.experiment.GovernorConfig());
      }
      if (config.getPhases() == null) {
        config.setPhases(new com.github.habench.control.experiment.PhaseConfig());
      }
      if (config.getChaos() == null) {
        config.setChaos(new com.github.habench.control.experiment.ChaosConfig());
      }
      if (config.getSnapshot() == null) {
        config.setSnapshot(new com.github.habench.control.experiment.SnapshotConfig());
      }
      if (config.getVerify() == null) {
        config.setVerify(new com.github.habench.control.experiment.VerifyConfig());
      }
      if (config.getReport() == null) {
        config.setReport(new com.github.habench.control.experiment.ReportConfig());
      }
      if (config.getDriver().getSysbench() == null) {
        config.getDriver().setSysbench(
            new com.github.habench.control.experiment.SysbenchConfig());
      }
      normalizeSysbenchMix(config.getDriver().getSysbench());
      if (config.getDriver().getTsbs() == null) {
        config.getDriver().setTsbs(new com.github.habench.control.experiment.TsbsConfig());
      }
      if (config.getDriver().getJmeter() == null) {
        config.getDriver().setJmeter(new com.github.habench.control.experiment.JmeterConfig());
      }
      config.setSourceYamlPath(new java.io.File(path).getAbsolutePath());
      return config;
    }
  }

  private static void normalizeSysbenchMix(
      com.github.habench.control.experiment.SysbenchConfig sysbench) {
    if (sysbench.getMix() == null) {
      sysbench.setMix(new com.github.habench.control.experiment.SysbenchMixConfig());
    }
  }
}
