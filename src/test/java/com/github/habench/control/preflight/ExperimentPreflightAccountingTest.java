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

package com.github.habench.control.preflight;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.github.habench.bench.tpcc.TpccAccounting;
import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.control.experiment.SnapshotConfig;
import com.github.habench.control.experiment.VerifyConfig;

class ExperimentPreflightAccountingTest {

  @Test
  void tpccAccountingRejectsNewOrderTable() {
    ExperimentConfig config = tpccAccounting(Arrays.asList("bmsql_new_order", "bmsql_history"));
    // Preflight also hits JDBC; only assert the helper used by preflight.
    assertTrue(TpccAccounting.isUnsafeForAccounting("bmsql_new_order"));
    assertFalse(TpccAccounting.isUnsafeForAccounting("bmsql_history"));
    assertTrue(config.getSnapshot().getTables().stream()
        .anyMatch(TpccAccounting::isUnsafeForAccounting));
  }

  @Test
  void recommendedTablesAreSafe() {
    for (String table : TpccAccounting.recommendedSnapshotTables()) {
      assertFalse(TpccAccounting.isUnsafeForAccounting(table), table);
    }
  }

  private static ExperimentConfig tpccAccounting(java.util.List<String> tables) {
    ExperimentConfig config = new ExperimentConfig();
    config.getDriver().setType("tpcc");
    VerifyConfig verify = new VerifyConfig();
    verify.setEnabled(true);
    verify.setAccountingHa(true);
    config.setVerify(verify);
    SnapshotConfig snapshot = new SnapshotConfig();
    snapshot.setEnabled(true);
    snapshot.setTables(tables);
    config.setSnapshot(snapshot);
    config.setConnections(Collections.emptyList());
    return config;
  }
}
