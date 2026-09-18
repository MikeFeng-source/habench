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

package com.github.habench.control.ha;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.control.experiment.SnapshotConfig;
import com.github.habench.control.experiment.VerifyConfig;

class InsertHaExperimentSupportTest {

  @Test
  void inactiveWhenVerifyOrSnapshotOff() {
    ExperimentConfig config = tsbsConfig();
    config.getVerify().setEnabled(false);
    assertFalse(InsertHaExperimentSupport.isActive(config));
  }

  @Test
  void activeForTsbsWhenSnapshotAndVerifyOn() {
    assertTrue(InsertHaExperimentSupport.isActive(tsbsConfig()));
    assertTrue(InsertHaExperimentSupport.isWriteBurstDriver(tsbsConfig()));
  }

  @Test
  void activeForSysbenchInsertOnly() {
    ExperimentConfig config = base("sysbench");
    config.getDriver().getSysbench().getMix().setPointSelect(0);
    config.getDriver().getSysbench().getMix().setSimpleRange(0);
    config.getDriver().getSysbench().getMix().setSumRange(0);
    config.getDriver().getSysbench().getMix().setOrderRange(0);
    config.getDriver().getSysbench().getMix().setDistinctRange(0);
    config.getDriver().getSysbench().getMix().setIndexUpdate(0);
    config.getDriver().getSysbench().getMix().setNonIndexUpdate(0);
    config.getDriver().getSysbench().getMix().setDelete(0);
    config.getDriver().getSysbench().getMix().setInsert(100);
    assertTrue(InsertHaExperimentSupport.isActive(config));
    assertFalse(InsertHaExperimentSupport.isWriteBurstDriver(config));
  }

  @Test
  void tpccRequiresAccountingHaFlag() {
    ExperimentConfig config = base("tpcc");
    assertFalse(InsertHaExperimentSupport.isActive(config));
    config.getVerify().setAccountingHa(true);
    assertTrue(InsertHaExperimentSupport.isActive(config));
  }

  private static ExperimentConfig tsbsConfig() {
    return base("tsbs");
  }

  private static ExperimentConfig base(String driverType) {
    ExperimentConfig config = new ExperimentConfig();
    config.setName("unit");
    config.getDriver().setType(driverType);
    VerifyConfig verify = new VerifyConfig();
    verify.setEnabled(true);
    config.setVerify(verify);
    SnapshotConfig snapshot = new SnapshotConfig();
    snapshot.setEnabled(true);
    snapshot.setTables(Arrays.asList("t1"));
    config.setSnapshot(snapshot);
    return config;
  }
}
