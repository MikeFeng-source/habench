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

package com.github.habench.control.experiment;

import java.util.ArrayList;
import java.util.List;

public class ExperimentConfig {
  private String name = "unnamed";
  /**
   * Product id from {@code config/db-capabilities.yaml} (e.g. kaiwudb, tidb).
   * Optional for legacy YAMLs; when set, preflight enforces HA/TSBS/scene rules.
   */
  private String databaseId = "";
  private DriverConfig driver = new DriverConfig();
  private GovernorConfig governor = new GovernorConfig();
  private PhaseConfig phases = new PhaseConfig();
  private ChaosConfig chaos = new ChaosConfig();
  private SnapshotConfig snapshot = new SnapshotConfig();
  private VerifyConfig verify = new VerifyConfig();
  private ReportConfig report = new ReportConfig();
  private List<ConnectionEndpoint> connections = new ArrayList<ConnectionEndpoint>();
  /** failover | round-robin | random */
  private String connectionStrategy = "failover";
  private int connectionRetries = 3;
  private int connectionRetryDelayMs = 1000;
  /**
   * Absolute path of the YAML this config was loaded from (set by loader / start-yaml).
   * Not required in YAML; used by auto report generation for {@code --experiment-yaml}.
   */
  private String sourceYamlPath;

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getDatabaseId() {
    return databaseId;
  }

  public void setDatabaseId(String databaseId) {
    this.databaseId = databaseId;
  }

  public DriverConfig getDriver() {
    return driver;
  }

  public void setDriver(DriverConfig driver) {
    this.driver = driver;
  }

  public GovernorConfig getGovernor() {
    return governor;
  }

  public void setGovernor(GovernorConfig governor) {
    this.governor = governor;
  }

  public PhaseConfig getPhases() {
    return phases;
  }

  public void setPhases(PhaseConfig phases) {
    this.phases = phases;
  }

  public ChaosConfig getChaos() {
    return chaos;
  }

  public void setChaos(ChaosConfig chaos) {
    this.chaos = chaos;
  }

  public SnapshotConfig getSnapshot() {
    return snapshot;
  }

  public void setSnapshot(SnapshotConfig snapshot) {
    this.snapshot = snapshot;
  }

  public VerifyConfig getVerify() {
    return verify;
  }

  public void setVerify(VerifyConfig verify) {
    this.verify = verify;
  }

  public ReportConfig getReport() {
    return report;
  }

  public void setReport(ReportConfig report) {
    this.report = report;
  }

  public String getSourceYamlPath() {
    return sourceYamlPath;
  }

  public void setSourceYamlPath(String sourceYamlPath) {
    this.sourceYamlPath = sourceYamlPath;
  }

  public List<ConnectionEndpoint> getConnections() {
    return connections;
  }

  public void setConnections(List<ConnectionEndpoint> connections) {
    this.connections = connections;
  }

  public String getConnectionStrategy() {
    return connectionStrategy;
  }

  public void setConnectionStrategy(String connectionStrategy) {
    this.connectionStrategy = connectionStrategy;
  }

  public int getConnectionRetries() {
    return connectionRetries;
  }

  public void setConnectionRetries(int connectionRetries) {
    this.connectionRetries = connectionRetries;
  }

  public int getConnectionRetryDelayMs() {
    return connectionRetryDelayMs;
  }

  public void setConnectionRetryDelayMs(int connectionRetryDelayMs) {
    this.connectionRetryDelayMs = connectionRetryDelayMs;
  }
}
