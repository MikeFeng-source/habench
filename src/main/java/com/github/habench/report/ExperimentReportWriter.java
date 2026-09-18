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

package com.github.habench.report;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Map;

import com.github.habench.control.orchestrator.ExperimentEvent;
import com.github.habench.control.orchestrator.ExperimentRun;
import com.github.habench.control.verify.SnapshotDiff;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

public final class ExperimentReportWriter {
  private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

  private ExperimentReportWriter() {}

  public static File write(ExperimentRun run) throws Exception {
    String dirName = "habench-results/"
        + run.getExperimentId()
        + "_"
        + new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
    File dir = new File(dirName);
    if (!dir.exists() && !dir.mkdirs()) {
      throw new IllegalStateException("cannot create result dir " + dir.getPath());
    }

    JsonObject root = new JsonObject();
    root.addProperty("experiment_id", run.getExperimentId());
    root.addProperty("name", run.getConfig().getName());
    root.addProperty("phase", run.getPhase().name());
    root.addProperty("steady_tps", run.getSteadyTps());
    root.addProperty("fault_inject_ts", run.getFaultInjectTs());
    root.addProperty("fault_degraded_ts", run.getFaultDegradedTs());
    root.addProperty("fault_recover_ts", run.getFaultRecoverTs());
    root.addProperty("baseline_success_count", run.getBaselineSuccessCount());
    root.addProperty("post_success_count", run.getPostSuccessCount());

    if (run.getChaosInjection() != null) {
      JsonObject chaos = new JsonObject();
      chaos.addProperty("mode", run.getConfig().getChaos().getMode());
      chaos.addProperty("scenario", run.getChaosInjection().getScenario());
      if (run.getChaosInjection().getUid() != null) {
        chaos.addProperty("uid", run.getChaosInjection().getUid());
      }
      chaos.addProperty("command", run.getChaosInjection().getCommand());
      chaos.addProperty("destroyed", run.isChaosDestroyed());
      root.add("chaos", chaos);
    }

    JsonObject report = new JsonObject();
    report.addProperty("rto_ms", run.getReport().getRtoMs());
    report.addProperty("node_restart_ms", run.getReport().getNodeRestartMs());
    report.addProperty("rpo_requests", run.getReport().getRpoRequests());
    report.addProperty("rpo_data_rows", run.getReport().getRpoDataRows());
    report.addProperty("accounted_inserts", run.getReport().getAccountedInserts());
    if (run.getReport().getVerifyPassed() != null) {
      report.addProperty("verify_passed", run.getReport().getVerifyPassed());
    }
    if (run.getReport().getVerifyMessage() != null
        && !run.getReport().getVerifyMessage().isEmpty()) {
      report.addProperty("verify_message", run.getReport().getVerifyMessage());
    }
    if (!run.getCycleRtoMs().isEmpty()) {
      JsonArray cycles = new JsonArray();
      for (Long sample : run.getCycleRtoMs()) {
        cycles.add(sample != null ? sample : -1L);
      }
      report.add("cycle_rto_ms", cycles);
    }
    if (!run.getCycleNodeRestartMs().isEmpty()) {
      JsonArray cycles = new JsonArray();
      for (Long sample : run.getCycleNodeRestartMs()) {
        cycles.add(sample != null ? sample : -1L);
      }
      report.add("cycle_node_restart_ms", cycles);
    }
    root.add("report", report);

    if (run.getFailureReason() != null) {
      root.addProperty("failure_reason", run.getFailureReason());
    }

    JsonArray timeline = new JsonArray();
    for (ExperimentEvent event : run.getTimeline()) {
      JsonObject item = new JsonObject();
      item.addProperty("phase", event.getPhase().name());
      item.addProperty("ts", event.getTimestampMs());
      item.addProperty("message", event.getMessage());
      timeline.add(item);
    }
    root.add("timeline", timeline);

    if (run.getVerifyResult() != null) {
      JsonArray diffs = new JsonArray();
      for (SnapshotDiff diff : run.getVerifyResult().getDiffs()) {
        JsonObject d = new JsonObject();
        d.addProperty("table", diff.getTable());
        d.addProperty("baseline_rows", diff.getBaselineRows());
        d.addProperty("post_rows", diff.getPostRows());
        d.addProperty("delta", diff.getDelta());
        diffs.add(d);
      }
      root.add("snapshot_diffs", diffs);
    }

    if (run.getBaselineSnapshot() != null) {
      root.add("baseline_snapshot", countsJson(run.getBaselineSnapshot().getRowCounts()));
    }
    if (run.getPostSnapshot() != null) {
      root.add("post_snapshot", countsJson(run.getPostSnapshot().getRowCounts()));
    }

    File out = new File(dir, "report.json");
    try (BufferedWriter writer = new BufferedWriter(new FileWriter(out))) {
      writer.write(GSON.toJson(root));
    }
    return out;
  }

  private static JsonObject countsJson(Map<String, Long> counts) {
    JsonObject obj = new JsonObject();
    for (Map.Entry<String, Long> entry : counts.entrySet()) {
      obj.addProperty(entry.getKey(), entry.getValue());
    }
    return obj;
  }
}
