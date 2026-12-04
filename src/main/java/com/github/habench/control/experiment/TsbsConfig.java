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

/** TSBS subprocess settings (see external tsbs repo). */
public class TsbsConfig {
  /** Path to tsbs repo or bin directory; empty = auto (TSBS_HOME, sibling ../tsbs). */
  private String tsbsHome = "";
  /** Loader target: postgresql (default), TDengine, kaiwudb2.0, ... */
  private String target = "postgresql";
  private String useCase = "cpu-only";
  private int scale = 100;
  private long seed = 123;
  private String timestampStart = "2016-01-01T00:00:00Z";
  private String timestampEnd = "2016-01-02T00:00:00Z";
  private String logInterval = "10s";
  /** Pre-generated data file; generated under run dir when empty and generateData=true. */
  private String dataFile = "";
  private boolean generateData = true;
  private boolean gzipData = false;
  private int workers = 4;
  private int batchSize = 1000;
  private int reportingPeriodSec = 10;
  private boolean doCreateDb = true;
  private String dbName = "benchmark";
  private String user = "postgres";
  private String password = "postgres";
  private List<String> meHosts = new ArrayList<String>();
  private List<Integer> mePorts = new ArrayList<Integer>();
  private String aeHost = "";
  private int aePort = 19091;
  private String insertType = "insert";
  private String certDir = "";
  private int prepareSize = 1000;
  /** Device batch ordering for generate (0 = all devices per timestamp). */
  private int orderQuantity = 0;
  private int columns = 10;
  private boolean partition = true;
  private boolean runQueries = false;
  private String queryFile = "";
  private String queryType = "single-groupby-1-1-1";
  private int queryCount = 1000;
  private String queryHost = "";
  private int queryPort = 26257;
  /**
   * When true, reload the data file until the driver stop signal (orchestrator
   * loadDuration / experiment end). Enables sustained TSBS HA + performance pressure
   * instead of a one-shot finite write burst.
   */
  private boolean loopData = false;

  public String getTsbsHome() {
    return tsbsHome;
  }

  public void setTsbsHome(String tsbsHome) {
    this.tsbsHome = tsbsHome;
  }

  public String getTarget() {
    return target;
  }

  public void setTarget(String target) {
    this.target = target;
  }

  public String getUseCase() {
    return useCase;
  }

  public void setUseCase(String useCase) {
    this.useCase = useCase;
  }

  public int getScale() {
    return scale;
  }

  public void setScale(int scale) {
    this.scale = scale;
  }

  public long getSeed() {
    return seed;
  }

  public void setSeed(long seed) {
    this.seed = seed;
  }

  public String getTimestampStart() {
    return timestampStart;
  }

  public void setTimestampStart(String timestampStart) {
    this.timestampStart = timestampStart;
  }

  public String getTimestampEnd() {
    return timestampEnd;
  }

  public void setTimestampEnd(String timestampEnd) {
    this.timestampEnd = timestampEnd;
  }

  public String getLogInterval() {
    return logInterval;
  }

  public void setLogInterval(String logInterval) {
    this.logInterval = logInterval;
  }

  public String getDataFile() {
    return dataFile;
  }

  public void setDataFile(String dataFile) {
    this.dataFile = dataFile;
  }

  public boolean isGenerateData() {
    return generateData;
  }

  public void setGenerateData(boolean generateData) {
    this.generateData = generateData;
  }

  public boolean isGzipData() {
    return gzipData;
  }

  public void setGzipData(boolean gzipData) {
    this.gzipData = gzipData;
  }

  public int getWorkers() {
    return workers;
  }

  public void setWorkers(int workers) {
    this.workers = workers;
  }

  public int getBatchSize() {
    return batchSize;
  }

  public void setBatchSize(int batchSize) {
    this.batchSize = batchSize;
  }

  public int getReportingPeriodSec() {
    return reportingPeriodSec;
  }

  public void setReportingPeriodSec(int reportingPeriodSec) {
    this.reportingPeriodSec = reportingPeriodSec;
  }

  public boolean isDoCreateDb() {
    return doCreateDb;
  }

  public void setDoCreateDb(boolean doCreateDb) {
    this.doCreateDb = doCreateDb;
  }

  public String getDbName() {
    return dbName;
  }

  public void setDbName(String dbName) {
    this.dbName = dbName;
  }

  public String getUser() {
    return user;
  }

  public void setUser(String user) {
    this.user = user;
  }

  public String getPassword() {
    return password;
  }

  public void setPassword(String password) {
    this.password = password;
  }

  public List<String> getMeHosts() {
    return meHosts;
  }

  public void setMeHosts(List<String> meHosts) {
    this.meHosts = meHosts;
  }

  public String getAeHost() {
    return aeHost;
  }

  public void setAeHost(String aeHost) {
    this.aeHost = aeHost;
  }

  public int getAePort() {
    return aePort;
  }

  public void setAePort(int aePort) {
    this.aePort = aePort;
  }

  public List<Integer> getMePorts() {
    return mePorts;
  }

  public void setMePorts(List<Integer> mePorts) {
    this.mePorts = mePorts;
  }

  public String getInsertType() {
    return insertType;
  }

  public void setInsertType(String insertType) {
    this.insertType = insertType;
  }

  public String getCertDir() {
    return certDir;
  }

  public void setCertDir(String certDir) {
    this.certDir = certDir;
  }

  public int getPrepareSize() {
    return prepareSize;
  }

  public void setPrepareSize(int prepareSize) {
    this.prepareSize = prepareSize;
  }

  public int getOrderQuantity() {
    return orderQuantity;
  }

  public void setOrderQuantity(int orderQuantity) {
    this.orderQuantity = orderQuantity;
  }

  public int getColumns() {
    return columns;
  }

  public void setColumns(int columns) {
    this.columns = columns;
  }

  public boolean isPartition() {
    return partition;
  }

  public void setPartition(boolean partition) {
    this.partition = partition;
  }

  public boolean isRunQueries() {
    return runQueries;
  }

  public void setRunQueries(boolean runQueries) {
    this.runQueries = runQueries;
  }

  public String getQueryFile() {
    return queryFile;
  }

  public void setQueryFile(String queryFile) {
    this.queryFile = queryFile;
  }

  public String getQueryType() {
    return queryType;
  }

  public void setQueryType(String queryType) {
    this.queryType = queryType;
  }

  public int getQueryCount() {
    return queryCount;
  }

  public void setQueryCount(int queryCount) {
    this.queryCount = queryCount;
  }

  public String getQueryHost() {
    return queryHost;
  }

  public void setQueryHost(String queryHost) {
    this.queryHost = queryHost;
  }

  public int getQueryPort() {
    return queryPort;
  }

  public void setQueryPort(int queryPort) {
    this.queryPort = queryPort;
  }

  public boolean isLoopData() {
    return loopData;
  }

  public void setLoopData(boolean loopData) {
    this.loopData = loopData;
  }

  /** Data format flag for tsbs_generate_data (defaults to target). */
  public String dataFormat() {
    return target != null && !target.isEmpty() ? target : "postgresql";
  }
}
