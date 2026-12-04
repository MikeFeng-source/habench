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

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * External Apache JMeter runner for kwjdbc-svt industry scenarios
 * ({@code shig}/{@code baoguang}/{@code digital_ent}/{@code pipec}/{@code sgcc}).
 */
public class JmeterConfig {
  /** Apache JMeter home; empty → {@code JMETER_HOME} env or common local install paths. */
  private String home = "";
  /** Root of vendored kwjdbc-svt (scenarios + resources + lib). Empty → auto under repo. */
  private String scenarioRoot = "";
  /** Seed config parent passed as {@code -Juser.seed_conf_path}; empty → {@code <scenarioRoot>/resources}. */
  private String seedConfPath = "";
  /** Override plan.jmx path; empty → {@code <scenarioRoot>/scenarios/<type>/plans/plan.jmx}. */
  private String jmxFile = "";
  /** Directory for JTL / logs; empty → {@code target/run/jmeter-results/<run>}. */
  private String resultDir = "";
  /** Extra {@code -Jkey=value} properties merged after connection defaults. */
  private Map<String, String> props = new LinkedHashMap<String, String>();
  /** Run scenario {@code setup.sh} during prepare (generates create.sql). */
  private boolean runSetup = true;
  /** Symlink/copy sampler + JDBC jars into {@code $JMETER_HOME/lib/ext}. */
  private boolean installExtJars = true;
  /** Soft-stop wait before SIGKILL (ms). */
  private int stopTimeoutMs = 30000;
  /** Optional sample CSV for sgcc ({@code -Juser.write.sample_data}). */
  private String sampleDataFile = "";

  public String getHome() {
    return home;
  }

  public void setHome(String home) {
    this.home = home;
  }

  public String getScenarioRoot() {
    return scenarioRoot;
  }

  public void setScenarioRoot(String scenarioRoot) {
    this.scenarioRoot = scenarioRoot;
  }

  public String getSeedConfPath() {
    return seedConfPath;
  }

  public void setSeedConfPath(String seedConfPath) {
    this.seedConfPath = seedConfPath;
  }

  public String getJmxFile() {
    return jmxFile;
  }

  public void setJmxFile(String jmxFile) {
    this.jmxFile = jmxFile;
  }

  public String getResultDir() {
    return resultDir;
  }

  public void setResultDir(String resultDir) {
    this.resultDir = resultDir;
  }

  public Map<String, String> getProps() {
    return props;
  }

  public void setProps(Map<String, String> props) {
    this.props = props != null ? props : new LinkedHashMap<String, String>();
  }

  public boolean isRunSetup() {
    return runSetup;
  }

  public void setRunSetup(boolean runSetup) {
    this.runSetup = runSetup;
  }

  public boolean isInstallExtJars() {
    return installExtJars;
  }

  public void setInstallExtJars(boolean installExtJars) {
    this.installExtJars = installExtJars;
  }

  public int getStopTimeoutMs() {
    return stopTimeoutMs;
  }

  public void setStopTimeoutMs(int stopTimeoutMs) {
    this.stopTimeoutMs = stopTimeoutMs;
  }

  public String getSampleDataFile() {
    return sampleDataFile;
  }

  public void setSampleDataFile(String sampleDataFile) {
    this.sampleDataFile = sampleDataFile;
  }
}
