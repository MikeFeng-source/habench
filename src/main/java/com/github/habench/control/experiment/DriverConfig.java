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

public class DriverConfig {
  private String type = "tpcc";
  private String propertiesFile = "props.postgresql";
  /**
   * When {@code type=tpcc}: create schema + load warehouses if {@code bmsql_warehouse}
   * is missing/empty (uses {@code propertiesFile} JDBC settings).
   */
  private boolean prepareSchema = false;
  /**
   * When {@code type=tpcc} and {@code prepareSchema=true}: always drop existing TPC-C
   * tables and reload (ignore "schema already present"). Used to repair missing indexes.
   */
  private boolean recreateSchema = false;
  private SysbenchConfig sysbench = new SysbenchConfig();
  private TsbsConfig tsbs = new TsbsConfig();
  private JmeterConfig jmeter = new JmeterConfig();

  public String getType() {
    return type;
  }

  public void setType(String type) {
    this.type = type;
  }

  public String getPropertiesFile() {
    return propertiesFile;
  }

  public void setPropertiesFile(String propertiesFile) {
    this.propertiesFile = propertiesFile;
  }

  public boolean isPrepareSchema() {
    return prepareSchema;
  }

  public void setPrepareSchema(boolean prepareSchema) {
    this.prepareSchema = prepareSchema;
  }

  public boolean isRecreateSchema() {
    return recreateSchema;
  }

  public void setRecreateSchema(boolean recreateSchema) {
    this.recreateSchema = recreateSchema;
  }

  public SysbenchConfig getSysbench() {
    return sysbench;
  }

  public void setSysbench(SysbenchConfig sysbench) {
    this.sysbench = sysbench;
  }

  public TsbsConfig getTsbs() {
    return tsbs;
  }

  public void setTsbs(TsbsConfig tsbs) {
    this.tsbs = tsbs;
  }

  public JmeterConfig getJmeter() {
    return jmeter;
  }

  public void setJmeter(JmeterConfig jmeter) {
    this.jmeter = jmeter;
  }
}
