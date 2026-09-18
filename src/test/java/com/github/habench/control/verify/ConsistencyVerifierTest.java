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

package com.github.habench.control.verify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.control.experiment.SnapshotConfig;
import com.github.habench.control.experiment.VerifyConfig;
import com.github.habench.control.orchestrator.ExperimentRun;

class ConsistencyVerifierTest {

  @AfterEach
  void tearDown() {
    HaInsertAccounting.reset();
  }

  @Test
  void disabledVerifyAlwaysPasses() {
    ExperimentConfig config = baseConfig();
    config.getVerify().setEnabled(false);
    ExperimentRun run = new ExperimentRun("t-disabled", config);

    VerifyResult result = new ConsistencyVerifier().verify(run, config.getVerify());

    assertTrue(result.isPassed());
    assertEquals("verify disabled", result.getMessage());
  }

  @Test
  void legacyPassesWhenRowDeltaWithinTolerance() {
    ExperimentConfig config = baseConfig();
    config.getVerify().setMaxRowDelta(10);
    ExperimentRun run = new ExperimentRun("t-legacy-ok", config);
    run.setBaselineSuccessCount(100);
    run.setPostSuccessCount(95);
    run.setBaselineSnapshot(snapshot("t1", 1000L));
    run.setPostSnapshot(snapshot("t1", 1005L));

    VerifyResult result = new ConsistencyVerifier().verify(run, config.getVerify());

    assertTrue(result.isPassed());
    assertEquals(5, result.getRpoRequests());
  }

  @Test
  void legacyDoesNotFailRpoAgainstMaxRowDelta() {
    ExperimentConfig config = baseConfig();
    config.getVerify().setMaxRowDelta(0);
    // rpo_requests=5 must not use maxRowDelta; default maxRpoRequests=-1 means not enforced
    ExperimentRun run = new ExperimentRun("t-legacy-rpo-informational", config);
    run.setBaselineSuccessCount(100);
    run.setPostSuccessCount(95);
    run.setBaselineSnapshot(snapshot("t1", 1000L));
    run.setPostSnapshot(snapshot("t1", 1000L));

    VerifyResult result = new ConsistencyVerifier().verify(run, config.getVerify());

    assertTrue(result.isPassed(), result.getMessage());
    assertEquals(5, result.getRpoRequests());
  }

  @Test
  void legacyFailsWhenRpoRequestsExceedMaxRpoRequests() {
    ExperimentConfig config = baseConfig();
    config.getVerify().setMaxRowDelta(100);
    config.getVerify().setMaxRpoRequests(2);
    ExperimentRun run = new ExperimentRun("t-legacy-rpo-fail", config);
    run.setBaselineSuccessCount(100);
    run.setPostSuccessCount(95);
    run.setBaselineSnapshot(snapshot("t1", 1000L));
    run.setPostSnapshot(snapshot("t1", 1000L));

    VerifyResult result = new ConsistencyVerifier().verify(run, config.getVerify());

    assertFalse(result.isPassed());
    assertTrue(result.getMessage().contains("rpo_requests"));
  }

  @Test
  void legacyFailsWhenRowDeltaExceedsTolerance() {
    ExperimentConfig config = baseConfig();
    config.getVerify().setMaxRowDelta(0);
    ExperimentRun run = new ExperimentRun("t-legacy-fail", config);
    run.setBaselineSuccessCount(100);
    run.setPostSuccessCount(100);
    run.setBaselineSnapshot(snapshot("t1", 1000L));
    run.setPostSnapshot(snapshot("t1", 1010L));

    VerifyResult result = new ConsistencyVerifier().verify(run, config.getVerify());

    assertFalse(result.isPassed());
    assertTrue(result.getMessage().contains("t1"));
  }

  @Test
  void insertHaPassesWhenPostMatchesBaselinePlusAccounted() {
    ExperimentConfig config = insertHaConfig();
    ExperimentRun run = new ExperimentRun("t-insert-ok", config);
    run.setBaselineSnapshot(snapshot("sbtest1", 100L));
    run.setPostSnapshot(snapshot("sbtest1", 130L));
    HaInsertAccounting.reset();
    for (int i = 0; i < 30; i++) {
      HaInsertAccounting.recordInsert("sbtest1");
    }

    VerifyResult result = new ConsistencyVerifier().verify(run, config.getVerify());

    assertTrue(result.isPassed(), result.getMessage());
    // rpo_requests = missing rows vs baseline+accounted (0 when consistent)
    assertEquals(0, result.getRpoRequests());
  }

  @Test
  void insertHaFailsWhenRowsMissing() {
    ExperimentConfig config = insertHaConfig();
    config.getVerify().setMaxRowDelta(0);
    ExperimentRun run = new ExperimentRun("t-insert-fail", config);
    run.setBaselineSnapshot(snapshot("sbtest1", 100L));
    run.setPostSnapshot(snapshot("sbtest1", 110L));
    HaInsertAccounting.reset();
    for (int i = 0; i < 30; i++) {
      HaInsertAccounting.recordInsert("sbtest1");
    }

    VerifyResult result = new ConsistencyVerifier().verify(run, config.getVerify());

    assertFalse(result.isPassed());
    assertTrue(result.getMessage().contains("sbtest1"));
    // expected 130, post 110 → 20 missing
    assertEquals(20, result.getRpoRequests());
  }

  @Test
  void tsbsAccountingHaPassesWhenPostMatchesBaselinePlusAccounted() {
    ExperimentConfig config = baseConfig();
    config.getDriver().setType("tsbs");
    config.getSnapshot().setTables(Arrays.asList("benchmark.cpu"));
    ExperimentRun run = new ExperimentRun("t-tsbs-ok", config);
    run.setBaselineSnapshot(snapshot("benchmark.cpu", 10L));
    run.setPostSnapshot(snapshot("benchmark.cpu", 40L));
    HaInsertAccounting.reset();
    HaInsertAccounting.recordInserts("benchmark.cpu", 30L);

    VerifyResult result = new ConsistencyVerifier().verify(run, config.getVerify());

    assertTrue(result.isPassed(), result.getMessage());
    assertEquals(0, result.getRpoRequests());
  }

  @Test
  void accountingHaFlagForcesPathForTpcc() {
    ExperimentConfig config = baseConfig();
    config.getDriver().setType("tpcc");
    config.getVerify().setAccountingHa(true);
    config.getSnapshot().setTables(Arrays.asList("bmsql_new_order"));
    ExperimentRun run = new ExperimentRun("t-tpcc-accounting", config);
    run.setBaselineSnapshot(snapshot("bmsql_new_order", 100L));
    run.setPostSnapshot(snapshot("bmsql_new_order", 100L));
    HaInsertAccounting.reset();

    VerifyResult result = new ConsistencyVerifier().verify(run, config.getVerify());

    assertTrue(result.isPassed(), result.getMessage());
  }

  @Test
  void accountingHaAllowsMaxRowDeltaTolerance() {
    ExperimentConfig config = baseConfig();
    config.getDriver().setType("tpcc");
    config.getVerify().setAccountingHa(true);
    config.getVerify().setMaxRowDelta(2);
    config.getSnapshot().setTables(Arrays.asList("bmsql_history"));
    ExperimentRun run = new ExperimentRun("t-tpcc-delta-tol", config);
    run.setBaselineSnapshot(snapshot("bmsql_history", 100L));
    // accounted 10 => expected 110; post 109 => delta -1 within maxRowDelta=2
    run.setPostSnapshot(snapshot("bmsql_history", 109L));
    HaInsertAccounting.reset();
    HaInsertAccounting.recordInserts("bmsql_history", 10L);

    VerifyResult result = new ConsistencyVerifier().verify(run, config.getVerify());

    assertTrue(result.isPassed(), result.getMessage());
  }

  @Test
  void perFaultRpoUsesWorstMissingAndKeepsAudits() {
    ExperimentConfig config = insertHaConfig();
    config.getVerify().setRpoWindow("per-fault");
    config.getVerify().setMaxRowDelta(0);
    ExperimentRun run = new ExperimentRun("t-per-fault-ok", config);
    // cycle1: consistent; cycle2: 3 missing → report worst
    run.addFaultRpoSample(new FaultRpoSample(1, 100L, 120L, 20L, 0L, 0L));
    run.addFaultRpoSample(new FaultRpoSample(2, 200L, 217L, 20L, 3L, 3L));

    VerifyResult result = new ConsistencyVerifier().verify(run, config.getVerify());

    assertFalse(result.isPassed());
    assertEquals(3, result.getRpoRequests());
    assertEquals(2, result.getInsertAudits().size());
    assertTrue(result.getMessage().contains("cycle 2"));
  }

  @Test
  void perFaultRpoPassesWithinTolerance() {
    ExperimentConfig config = insertHaConfig();
    config.getVerify().setRpoWindow("per-fault");
    config.getVerify().setMaxRowDelta(2);
    ExperimentRun run = new ExperimentRun("t-per-fault-tol", config);
    run.addFaultRpoSample(new FaultRpoSample(1, 100L, 119L, 20L, 1L, 1L));

    VerifyResult result = new ConsistencyVerifier().verify(run, config.getVerify());

    assertTrue(result.isPassed(), result.getMessage());
    assertEquals(1, result.getRpoRequests());
    assertEquals(1, result.getInsertAudits().size());
  }

  private static ExperimentConfig baseConfig() {
    ExperimentConfig config = new ExperimentConfig();
    config.setName("unit");
    config.getDriver().setType("tpcc");
    VerifyConfig verify = new VerifyConfig();
    verify.setEnabled(true);
    verify.setMaxRowDelta(0);
    config.setVerify(verify);
    SnapshotConfig snapshot = new SnapshotConfig();
    snapshot.setEnabled(true);
    snapshot.setTables(Arrays.asList("t1"));
    config.setSnapshot(snapshot);
    return config;
  }

  private static ExperimentConfig insertHaConfig() {
    ExperimentConfig config = baseConfig();
    config.getDriver().setType("sysbench");
    config.getDriver().getSysbench().getMix().setPointSelect(0);
    config.getDriver().getSysbench().getMix().setSimpleRange(0);
    config.getDriver().getSysbench().getMix().setSumRange(0);
    config.getDriver().getSysbench().getMix().setOrderRange(0);
    config.getDriver().getSysbench().getMix().setDistinctRange(0);
    config.getDriver().getSysbench().getMix().setIndexUpdate(0);
    config.getDriver().getSysbench().getMix().setNonIndexUpdate(0);
    config.getDriver().getSysbench().getMix().setDelete(0);
    config.getDriver().getSysbench().getMix().setInsert(100);
    config.getSnapshot().setTables(Arrays.asList("sbtest1"));
    return config;
  }

  private static DataSnapshot snapshot(String table, long rows) {
    Map<String, Long> counts = new LinkedHashMap<String, Long>();
    counts.put(table, Long.valueOf(rows));
    return new DataSnapshot(System.currentTimeMillis(), counts);
  }
}
