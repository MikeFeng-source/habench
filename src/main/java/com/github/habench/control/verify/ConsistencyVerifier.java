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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.control.experiment.SnapshotConfig;
import com.github.habench.control.experiment.VerifyConfig;
import com.github.habench.control.ha.InsertHaExperimentSupport;
import com.github.habench.control.orchestrator.ExperimentRun;

public final class ConsistencyVerifier {
  private static final Logger log = LogManager.getLogger(ConsistencyVerifier.class);

  private final SnapshotService snapshotService = new SnapshotService();

  public VerifyResult verify(ExperimentRun run, VerifyConfig config) {
    if (!config.isEnabled()) {
      return new VerifyResult(true, "verify disabled", 0);
    }
    if (InsertHaExperimentSupport.isActive(run.getConfig())) {
      return verifyInsertHa(run, config);
    }
    return verifyLegacy(run, config);
  }

  private VerifyResult verifyInsertHa(ExperimentRun run, VerifyConfig config) {
    if (run.getFaultRpoSamples() != null && !run.getFaultRpoSamples().isEmpty()) {
      return verifyPerFaultRpo(run, config);
    }

    DataSnapshot baseline = run.getBaselineSnapshot();
    DataSnapshot post = run.getPostSnapshot();
    if (baseline == null || post == null) {
      return new VerifyResult(false, "insert HA verify requires baseline and post snapshots", 0);
    }

    Map<String, Long> accounted = HaInsertAccounting.snapshotByTable();
    long accountedTotal = HaInsertAccounting.totalInserts();
    SnapshotConfig snapshotConfig = run.getConfig().getSnapshot();
    List<String> tables = snapshotConfig != null ? snapshotConfig.getTables() : null;
    if (tables == null || tables.isEmpty()) {
      tables = new ArrayList<String>(baseline.getRowCounts().keySet());
    }

    boolean passed = true;
    StringBuilder message = new StringBuilder();

    long baselineTotal = 0;
    long postTotal = 0;
    List<SnapshotDiff> diffs = new ArrayList<SnapshotDiff>();
    List<VerifyResult.InsertTableAudit> audits = new ArrayList<VerifyResult.InsertTableAudit>();

    for (String table : tables) {
      long baseRows = baseline.getRowCounts().containsKey(table) ? baseline.getRowCounts().get(table) : 0L;
      long postRows = post.getRowCounts().containsKey(table) ? post.getRowCounts().get(table) : 0L;
      long inserts = accounted.containsKey(table) ? accounted.get(table) : 0L;
      long expected = baseRows + inserts;
      long delta = postRows - expected;

      baselineTotal += baseRows;
      postTotal += postRows;

      diffs.add(new SnapshotDiff(table, baseRows, postRows));
      audits.add(new VerifyResult.InsertTableAudit(table, baseRows, postRows, inserts,
          expected, delta));

      if (Math.abs(delta) > config.getMaxRowDelta()) {
        passed = false;
        message.append(table).append(" expected=").append(expected)
            .append(" actual=").append(postRows).append(" delta=").append(delta).append("; ");
      }
    }

    long expectedTotal = baselineTotal + accountedTotal;
    long totalDelta = postTotal - expectedTotal;
    if (Math.abs(totalDelta) > config.getMaxRowDelta()) {
      passed = false;
      message.append("total expected=").append(expectedTotal)
          .append(" actual=").append(postTotal)
          .append(" accountedInserts=").append(accountedTotal)
          .append(" delta=").append(totalDelta).append("; ");
    }

    // RPO for accounting HA = rows the client counted as committed but DB is missing
    // (not the accounted insert total — that was a historical mislabel).
    long missingRows = Math.max(0L, expectedTotal - postTotal);

    if (!passed) {
      log.warn("Insert HA verify failed: {}", message);
      VerifyResult failed = new VerifyResult(false, message.toString().trim(), missingRows);
      for (SnapshotDiff diff : diffs) {
        failed.addDiff(diff);
      }
      for (VerifyResult.InsertTableAudit audit : audits) {
        failed.addInsertAudit(audit);
      }
      return failed;
    }

    log.info("Insert HA verify passed: baseline={} inserts={} post={} missingRows={}",
        baselineTotal, accountedTotal, postTotal, missingRows);
    VerifyResult result = new VerifyResult(true, "insert HA consistency passed", missingRows);
    for (SnapshotDiff diff : diffs) {
      result.addDiff(diff);
    }
    for (VerifyResult.InsertTableAudit audit : audits) {
      result.addInsertAudit(audit);
    }
    return result;
  }

  /**
   * Per-fault RPO: each sample is a short inject→recover window. Pass if every cycle's
   * absDelta ≤ maxRowDelta; reported rpo_requests = worst missing rows.
   */
  private VerifyResult verifyPerFaultRpo(ExperimentRun run, VerifyConfig config) {
    boolean passed = true;
    StringBuilder message = new StringBuilder();
    long worstMissing = 0L;
    VerifyResult result = new VerifyResult(true, "per-fault RPO verify passed", 0);

    for (FaultRpoSample sample : run.getFaultRpoSamples()) {
      if (sample == null) {
        continue;
      }
      if (sample.getMissingRows() > worstMissing) {
        worstMissing = sample.getMissingRows();
      }
      if (sample.getAbsDelta() > config.getMaxRowDelta()) {
        passed = false;
        message.append("cycle ").append(sample.getCycle())
            .append(" expected=")
            .append(sample.getBaselineRows() + sample.getAccountedInserts())
            .append(" actual=").append(sample.getPostRows())
            .append(" missing=").append(sample.getMissingRows())
            .append(" absDelta=").append(sample.getAbsDelta()).append("; ");
      }
      String label = "fault-cycle-" + sample.getCycle();
      result.addDiff(new SnapshotDiff(label, sample.getBaselineRows(), sample.getPostRows()));
      result.addInsertAudit(new VerifyResult.InsertTableAudit(label, sample.getBaselineRows(),
          sample.getPostRows(), sample.getAccountedInserts(),
          sample.getBaselineRows() + sample.getAccountedInserts(),
          sample.getPostRows() - (sample.getBaselineRows() + sample.getAccountedInserts())));
    }

    if (!passed) {
      log.warn("Per-fault RPO verify failed: {}", message);
      VerifyResult failed = new VerifyResult(false, message.toString().trim(), worstMissing);
      for (SnapshotDiff diff : result.getDiffs()) {
        failed.addDiff(diff);
      }
      for (VerifyResult.InsertTableAudit audit : result.getInsertAudits()) {
        failed.addInsertAudit(audit);
      }
      return failed;
    }

    log.info("Per-fault RPO verify passed: cycles={} worstMissing={}",
        run.getFaultRpoSamples().size(), worstMissing);
    VerifyResult passedResult = new VerifyResult(true,
        "per-fault RPO verify passed (" + run.getFaultRpoSamples().size() + " cycle(s))",
        worstMissing);
    for (SnapshotDiff diff : result.getDiffs()) {
      passedResult.addDiff(diff);
    }
    for (VerifyResult.InsertTableAudit audit : result.getInsertAudits()) {
      passedResult.addInsertAudit(audit);
    }
    return passedResult;
  }

  private VerifyResult verifyLegacy(ExperimentRun run, VerifyConfig config) {
    long rpoRequests = Math.max(0, run.getBaselineSuccessCount() - run.getPostSuccessCount());
    VerifyResult result = new VerifyResult(true, "consistency verify passed", rpoRequests);
    boolean passed = true;
    StringBuilder message = new StringBuilder();

    if (run.getBaselineSnapshot() != null && run.getPostSnapshot() != null) {
      for (SnapshotDiff diff : snapshotService.diff(run.getBaselineSnapshot(), run.getPostSnapshot())) {
        result.addDiff(diff);
        if (Math.abs(diff.getDelta()) > config.getMaxRowDelta()) {
          passed = false;
          message.append(diff.getTable()).append(" delta=").append(diff.getDelta()).append("; ");
        }
      }
    }

    // maxRowDelta is row-count only; RPO success-count uses maxRpoRequests (<0 = not enforced).
    if (config.getMaxRpoRequests() >= 0 && rpoRequests > config.getMaxRpoRequests()) {
      passed = false;
      message.append("rpo_requests=").append(rpoRequests)
          .append(" maxRpoRequests=").append(config.getMaxRpoRequests()).append("; ");
    }

    if (!passed) {
      log.warn("Consistency verify failed: {}", message);
      VerifyResult failed = new VerifyResult(false, message.toString().trim(), rpoRequests);
      if (run.getBaselineSnapshot() != null && run.getPostSnapshot() != null) {
        for (SnapshotDiff diff : snapshotService.diff(run.getBaselineSnapshot(), run.getPostSnapshot())) {
          failed.addDiff(diff);
        }
      }
      return failed;
    }
    return result;
  }
}
