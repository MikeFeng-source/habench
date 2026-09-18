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

public class SysbenchConfig {
  private int tables = 4;
  private int tableSize = 10000;
  private int threads = 8;
  private int reportIntervalSec = 10;
  private int rangeSize = 100;
  private boolean recreateSchema = false;
  private String tablePrefix = "sbtest";
  private SysbenchMixConfig mix = new SysbenchMixConfig();

  public int getTables() {
    return tables;
  }

  public void setTables(int tables) {
    this.tables = tables;
  }

  public int getTableSize() {
    return tableSize;
  }

  public void setTableSize(int tableSize) {
    this.tableSize = tableSize;
  }

  public int getThreads() {
    return threads;
  }

  public void setThreads(int threads) {
    this.threads = threads;
  }

  public int getReportIntervalSec() {
    return reportIntervalSec;
  }

  public void setReportIntervalSec(int reportIntervalSec) {
    this.reportIntervalSec = reportIntervalSec;
  }

  public int getRangeSize() {
    return rangeSize;
  }

  public void setRangeSize(int rangeSize) {
    this.rangeSize = rangeSize;
  }

  public boolean isRecreateSchema() {
    return recreateSchema;
  }

  public void setRecreateSchema(boolean recreateSchema) {
    this.recreateSchema = recreateSchema;
  }

  public String getTablePrefix() {
    return tablePrefix;
  }

  public void setTablePrefix(String tablePrefix) {
    this.tablePrefix = tablePrefix;
  }

  public SysbenchMixConfig getMix() {
    return mix;
  }

  public void setMix(SysbenchMixConfig mix) {
    this.mix = mix;
  }
}
