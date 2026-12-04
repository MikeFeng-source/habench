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

package com.github.habench.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.github.habench.ui.ExperimentStateHolder;
import com.github.habench.control.experiment.ChaosBladeTarget;
import com.github.habench.control.experiment.ChaosConfig;
import com.github.habench.control.experiment.ConnectionEndpoint;
import com.github.habench.control.experiment.DriverConfig;
import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.control.experiment.ExperimentPhase;
import com.github.habench.control.experiment.SysbenchConfig;
import com.github.habench.control.experiment.SysbenchMixConfig;
import com.github.habench.control.experiment.TsbsConfig;
import com.github.habench.control.orchestrator.ExperimentEvent;
import com.github.habench.control.orchestrator.ExperimentReport;
import com.github.habench.control.ha.InsertHaExperimentSupport;
import com.github.habench.control.orchestrator.ExperimentRun;
import com.github.habench.control.verify.SnapshotDiff;
import com.github.habench.control.verify.VerifyResult;

public final class ExperimentStatePublisher {
  private ExperimentStatePublisher() {}

  /** Rich experiment state (same payload as UI {@code /api/experiments/current}). */
  public static Map<String, Object> snapshot(ExperimentRun run) {
    return toMap(run);
  }

  public static void publish(ExperimentRun run) {
    Map<String, Object> state = toMap(run);
    ExperimentStateHolder.update(state);
    com.github.habench.ui.ingest.UiIngestClient client =
        com.github.habench.ui.ingest.UiIngestClient.get();
    if (client != null) {
      client.publishExperimentState(state);
    }
  }

  public static void clear() {
    ExperimentStateHolder.update(null);
    com.github.habench.ui.ingest.UiIngestClient client =
        com.github.habench.ui.ingest.UiIngestClient.get();
    if (client != null) {
      java.util.Map<String, Object> cleared = new java.util.LinkedHashMap<String, Object>();
      cleared.put("phase", "IDLE");
      client.publishExperimentState(cleared);
    }
  }

  private static Map<String, Object> toMap(ExperimentRun run) {
    Map<String, Object> root = new LinkedHashMap<String, Object>();
    root.put("experiment_id", run.getExperimentId());
    root.put("name", run.getConfig().getName());
    root.put("driver_type", run.getConfig().getDriver().getType());
    root.put("prepare_schema", run.getConfig().getDriver().isPrepareSchema());
    boolean recreateSchema = run.getConfig().getDriver().isRecreateSchema()
        || (run.getConfig().getDriver().getSysbench() != null
            && run.getConfig().getDriver().getSysbench().isRecreateSchema());
    root.put("recreate_schema", recreateSchema);
    root.put("phase", run.getPhase().name());
    root.put("steady_tps", run.getSteadyTps());
    root.put("fault_inject_ts", nullableTs(run.getFaultInjectTs()));
    root.put("fault_degraded_ts", nullableTs(run.getFaultDegradedTs()));
    root.put("fault_recover_ts", nullableTs(run.getFaultRecoverTs()));
    root.put("baseline_success_count", run.getBaselineSuccessCount());
    root.put("post_success_count", run.getPostSuccessCount());
    root.put("chaos_enabled", run.getConfig().getChaos().isEnabled());
    root.put("insert_ha_verify", InsertHaExperimentSupport.isActive(run.getConfig()));
    root.put("chaos", chaosJson(run));
    root.put("environment", environmentJson(run.getConfig()));
    root.put("governor", governorJson(run.getConfig()));
    root.put("workload", workloadJson(run.getConfig()));
    root.put("test_kind", testKindFromConfig(run.getConfig()));

    if (run.getFailureReason() != null) {
      root.put("failure_reason", run.getFailureReason());
    }

    root.put("timeline", timelineJson(run.getTimeline()));
    root.put("markers", buildMarkers(run));
    root.put("report", reportJson(run));

    if (run.getVerifyResult() != null) {
      root.put("verify", verifyJson(run.getVerifyResult()));
    }

    if (run.getBaselineSnapshot() != null) {
      root.put("baseline_snapshot", run.getBaselineSnapshot().getRowCounts());
    }
    if (run.getPostSnapshot() != null) {
      root.put("post_snapshot", run.getPostSnapshot().getRowCounts());
    }

    if (run.getConfig().getSourceYamlPath() != null
        && !run.getConfig().getSourceYamlPath().trim().isEmpty()) {
      root.put("source_yaml_path", run.getConfig().getSourceYamlPath().trim());
    }

    return root;
  }

  private static List<Map<String, Object>> timelineJson(List<ExperimentEvent> events) {
    List<Map<String, Object>> list = new ArrayList<Map<String, Object>>();
    for (ExperimentEvent event : events) {
      Map<String, Object> item = new LinkedHashMap<String, Object>();
      item.put("phase", event.getPhase().name());
      item.put("ts", event.getTimestampMs());
      item.put("message", event.getMessage());
      list.add(item);
    }
    return list;
  }

  private static List<Map<String, Object>> buildMarkers(ExperimentRun run) {
    List<Map<String, Object>> markers = new ArrayList<Map<String, Object>>();

    for (ExperimentEvent event : run.getTimeline()) {
      String msg = event.getMessage() != null ? event.getMessage() : "";
      String lower = msg.toLowerCase();
      long ts = event.getTimestampMs();
      if (event.getPhase() == ExperimentPhase.FAULT_INJECTING && lower.contains("fault injected")) {
        markers.add(marker(ts, "故障注入", "inject"));
      } else if (event.getPhase() == ExperimentPhase.RECOVERING
          && lower.contains("node restart duration=")) {
        markers.add(marker(ts, "节点拉起完成", "node_restart"));
      } else if (event.getPhase() == ExperimentPhase.RECOVERING
          && (lower.contains("failover rto=") || lower.contains("recovered"))) {
        markers.add(marker(ts, "业务恢复", "recover"));
      }
    }

    if (!hasMarkerKind(markers, "inject") && run.getFaultInjectTs() > 0) {
      markers.add(marker(run.getFaultInjectTs(), "故障注入", "inject"));
    }
    if (run.getFaultDegradedTs() > 0) {
      markers.add(marker(run.getFaultDegradedTs(), "业务跌落", "degraded"));
    }
    if (!hasMarkerKind(markers, "recover") && run.getFaultRecoverTs() > 0) {
      markers.add(marker(run.getFaultRecoverTs(), "业务恢复", "recover"));
    }

    ExperimentPhase lastPhase = null;
    for (ExperimentEvent event : run.getTimeline()) {
      if (event.getPhase() == lastPhase) {
        continue;
      }
      lastPhase = event.getPhase();
      if (event.getPhase() == ExperimentPhase.FAULT_INJECTING
          || event.getPhase() == ExperimentPhase.DEGRADED
          || event.getPhase() == ExperimentPhase.RECOVERING) {
        continue;
      }
      markers.add(marker(event.getTimestampMs(), phaseLabel(event.getPhase()), "phase"));
    }

    markers.sort(new java.util.Comparator<Map<String, Object>>() {
      @Override
      public int compare(Map<String, Object> a, Map<String, Object> b) {
        long ta = ((Number) a.get("ts")).longValue();
        long tb = ((Number) b.get("ts")).longValue();
        return Long.compare(ta, tb);
      }
    });
    return markers;
  }

  private static boolean hasMarkerKind(List<Map<String, Object>> markers, String kind) {
    for (Map<String, Object> m : markers) {
      if (kind.equals(m.get("kind"))) {
        return true;
      }
    }
    return false;
  }

  private static Map<String, Object> marker(long ts, String label, String kind) {
    Map<String, Object> m = new LinkedHashMap<String, Object>();
    m.put("ts", ts);
    m.put("label", label);
    m.put("kind", kind);
    return m;
  }

  private static String phaseLabel(ExperimentPhase phase) {
    switch (phase) {
      case CREATED:
        return "已创建";
      case PREPARING:
        return "准备";
      case WARMING_UP:
        return "预热";
      case STEADY:
        return "稳态基线";
      case STEADY_POST:
        return "恢复后稳态";
      case VERIFYING:
        return "一致性验证";
      case COMPLETED:
        return "完成";
      case FAILED:
        return "失败";
      default:
        return phase.name();
    }
  }

  private static Map<String, Object> reportJson(ExperimentRun run) {
    ExperimentReport report = run.getReport();
    Map<String, Object> r = new LinkedHashMap<String, Object>();
    r.put("rto_ms", report.getRtoMs());
    r.put("node_restart_ms", report.getNodeRestartMs());
    r.put("rpo_requests", report.getRpoRequests());
    r.put("rpo_data_rows", report.getRpoDataRows());
    r.put("accounted_inserts", report.getAccountedInserts());
    if (report.getVerifyPassed() != null) {
      r.put("verify_passed", report.getVerifyPassed());
    }
    if (report.getVerifyMessage() != null && !report.getVerifyMessage().isEmpty()) {
      r.put("verify_message", report.getVerifyMessage());
    }
    r.put("steady_tps", report.getSteadyTps());
    if (run.getCycleRtoMs() != null && !run.getCycleRtoMs().isEmpty()) {
      r.put("cycle_rto_ms", new ArrayList<Long>(run.getCycleRtoMs()));
    }
    if (run.getCycleNodeRestartMs() != null && !run.getCycleNodeRestartMs().isEmpty()) {
      r.put("cycle_node_restart_ms", new ArrayList<Long>(run.getCycleNodeRestartMs()));
    }
    if (run.getFaultRpoSamples() != null && !run.getFaultRpoSamples().isEmpty()) {
      List<Map<String, Object>> samples = new ArrayList<Map<String, Object>>();
      List<Long> missing = new ArrayList<Long>();
      for (com.github.habench.control.verify.FaultRpoSample s : run.getFaultRpoSamples()) {
        if (s == null) {
          continue;
        }
        Map<String, Object> one = new LinkedHashMap<String, Object>();
        one.put("cycle", s.getCycle());
        one.put("baseline_rows", s.getBaselineRows());
        one.put("post_rows", s.getPostRows());
        one.put("accounted_inserts", s.getAccountedInserts());
        one.put("missing_rows", s.getMissingRows());
        one.put("abs_delta", s.getAbsDelta());
        samples.add(one);
        missing.add(s.getMissingRows());
      }
      r.put("fault_rpo_samples", samples);
      r.put("cycle_rpo_missing", missing);
      r.put("rpo_window", "per-fault");
    }
    return r;
  }

  private static Map<String, Object> verifyJson(VerifyResult verify) {
    Map<String, Object> v = new LinkedHashMap<String, Object>();
    v.put("passed", verify.isPassed());
    v.put("message", verify.getMessage());
    v.put("rpo_requests", verify.getRpoRequests());
    List<Map<String, Object>> diffs = new ArrayList<Map<String, Object>>();
    for (SnapshotDiff diff : verify.getDiffs()) {
      Map<String, Object> d = new LinkedHashMap<String, Object>();
      d.put("table", diff.getTable());
      d.put("baseline_rows", diff.getBaselineRows());
      d.put("post_rows", diff.getPostRows());
      d.put("delta", diff.getDelta());
      diffs.add(d);
    }
    v.put("diffs", diffs);
    List<Map<String, Object>> audits = new ArrayList<Map<String, Object>>();
    for (VerifyResult.InsertTableAudit audit : verify.getInsertAudits()) {
      Map<String, Object> a = new LinkedHashMap<String, Object>();
      a.put("table", audit.getTable());
      a.put("baseline_rows", audit.getBaselineRows());
      a.put("post_rows", audit.getPostRows());
      a.put("accounted_inserts", audit.getAccountedInserts());
      a.put("expected_rows", audit.getExpectedRows());
      a.put("delta", audit.getDelta());
      audits.add(a);
    }
    if (!audits.isEmpty()) {
      v.put("insert_audits", audits);
    }
    return v;
  }

  private static Object nullableTs(long ts) {
    return ts > 0 ? Long.valueOf(ts) : null;
  }

  private static Map<String, Object> chaosJson(ExperimentRun run) {
    Map<String, Object> chaos = new LinkedHashMap<String, Object>();
    chaos.put("mode", run.getConfig().getChaos().getMode());
    chaos.put("scenario", run.getConfig().getChaos().getScenario());
    chaos.put("target_host", run.getConfig().getChaos().getTargetHost());
    chaos.put("destroyed", run.isChaosDestroyed());
    if (run.getChaosInjection() != null) {
      chaos.put("uid", run.getChaosInjection().getUid());
      chaos.put("command", run.getChaosInjection().getCommand());
      chaos.put("inject_message", run.getChaosInjection().getMessage());
    }
    return chaos;
  }

  /**
   * Static experiment environment for HA reports: JDBC endpoints + recover/start commands.
   * (DB product version / host hardware are probed by the report skill when needed.)
   */
  private static Map<String, Object> environmentJson(ExperimentConfig config) {
    Map<String, Object> env = new LinkedHashMap<String, Object>();
    if (config == null) {
      return env;
    }
    env.put("connection_strategy", config.getConnectionStrategy());
    List<Map<String, Object>> connections = new ArrayList<Map<String, Object>>();
    if (config.getConnections() != null) {
      for (ConnectionEndpoint ep : config.getConnections()) {
        if (ep == null) {
          continue;
        }
        Map<String, Object> c = new LinkedHashMap<String, Object>();
        c.put("name", ep.getName());
        c.put("url", ep.getUrl());
        c.put("driver", ep.getDriver());
        c.put("user", ep.getUser());
        c.put("role", ep.getRole());
        connections.add(c);
      }
    }
    env.put("connections", connections);

    ChaosConfig chaos = config.getChaos();
    Map<String, Object> chaosEnv = new LinkedHashMap<String, Object>();
    if (chaos != null) {
      chaosEnv.put("ssh_user", chaos.getSshUser());
      chaosEnv.put("ssh_port", Integer.valueOf(chaos.getSshPort()));
      chaosEnv.put("ssh_identity_file", chaos.getSshIdentityFile());
      chaosEnv.put("cycle_interval_sec", Integer.valueOf(chaos.getCycleIntervalSec()));
      chaosEnv.put("recover_command", chaos.getRecoverCommand());
      List<Map<String, Object>> targets = new ArrayList<Map<String, Object>>();
      if (chaos.getBladeTargets() != null) {
        for (ChaosBladeTarget t : chaos.getBladeTargets()) {
          if (t == null) {
            continue;
          }
          Map<String, Object> row = new LinkedHashMap<String, Object>();
          row.put("target_host", t.getTargetHost());
          row.put("process_name", t.getProcessName());
          row.put("sql_port", Integer.valueOf(t.getSqlPort()));
          row.put("recover_command", t.getRecoverCommand());
          targets.add(row);
        }
      }
      chaosEnv.put("blade_targets", targets);
    }
    env.put("chaos", chaosEnv);
    return env;
  }

  private static Map<String, Object> governorJson(ExperimentConfig config) {
    Map<String, Object> gov = new LinkedHashMap<String, Object>();
    if (config == null || config.getGovernor() == null) {
      gov.put("enabled", Boolean.FALSE);
      gov.put("targetTps", Long.valueOf(0L));
      return gov;
    }
    gov.put("enabled", Boolean.valueOf(config.getGovernor().isEnabled()));
    gov.put("targetTps", Long.valueOf(config.getGovernor().getTargetTps()));
    return gov;
  }

  /**
   * Workload knobs for reports: scenario, concurrency, seed size, mix.
   */
  private static Map<String, Object> workloadJson(ExperimentConfig config) {
    Map<String, Object> w = new LinkedHashMap<String, Object>();
    if (config == null || config.getDriver() == null) {
      return w;
    }
    DriverConfig driver = config.getDriver();
    String type = driver.getType() != null ? driver.getType() : "";
    w.put("driver_type", type);
    w.put("properties_file", driver.getPropertiesFile());
    w.put("prepare_schema", Boolean.valueOf(driver.isPrepareSchema()));
    if ("sysbench".equalsIgnoreCase(type) && driver.getSysbench() != null) {
      SysbenchConfig sb = driver.getSysbench();
      w.put("tables", Integer.valueOf(sb.getTables()));
      w.put("table_size", Integer.valueOf(sb.getTableSize()));
      w.put("threads", Integer.valueOf(sb.getThreads()));
      w.put("recreate_schema", Boolean.valueOf(sb.isRecreateSchema()));
      w.put("table_prefix", sb.getTablePrefix());
      long seedRows = (long) sb.getTables() * (long) Math.max(0, sb.getTableSize());
      w.put("init_seed_rows", Long.valueOf(seedRows));
      if (sb.getMix() != null) {
        SysbenchMixConfig mix = sb.getMix();
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("point_select", Integer.valueOf(mix.getPointSelect()));
        m.put("simple_range", Integer.valueOf(mix.getSimpleRange()));
        m.put("sum_range", Integer.valueOf(mix.getSumRange()));
        m.put("order_range", Integer.valueOf(mix.getOrderRange()));
        m.put("distinct_range", Integer.valueOf(mix.getDistinctRange()));
        m.put("index_update", Integer.valueOf(mix.getIndexUpdate()));
        m.put("non_index_update", Integer.valueOf(mix.getNonIndexUpdate()));
        m.put("delete", Integer.valueOf(mix.getDelete()));
        m.put("insert", Integer.valueOf(mix.getInsert()));
        w.put("mix", m);
        w.put("mix_summary", summarizeSysbenchMix(mix));
      }
    } else if ("tsbs".equalsIgnoreCase(type) && driver.getTsbs() != null) {
      TsbsConfig ts = driver.getTsbs();
      w.put("tsbs_target", ts.getTarget());
      w.put("use_case", ts.getUseCase());
      w.put("scale", Integer.valueOf(ts.getScale()));
      w.put("workers", Integer.valueOf(ts.getWorkers()));
      w.put("batch_size", Integer.valueOf(ts.getBatchSize()));
      w.put("run_queries", Boolean.valueOf(ts.isRunQueries()));
      w.put("timestamp_start", ts.getTimestampStart());
      w.put("timestamp_end", ts.getTimestampEnd());
      w.put("generate_data", Boolean.valueOf(ts.isGenerateData()));
    } else if ("tpcc".equalsIgnoreCase(type)) {
      w.put("prepare_schema", Boolean.valueOf(driver.isPrepareSchema()));
      w.put("recreate_schema", Boolean.valueOf(driver.isRecreateSchema()));
      w.put("properties_file", driver.getPropertiesFile());
    } else if (com.github.habench.bench.jmeter.JMeterScenes.isJmeterScene(type)
        && driver.getJmeter() != null) {
      com.github.habench.control.experiment.JmeterConfig jm = driver.getJmeter();
      w.put("jmeter_scene", type);
      w.put("jmeter_home", jm.getHome());
      w.put("scenario_root", jm.getScenarioRoot());
      w.put("seed_conf_path", jm.getSeedConfPath());
      w.put("run_setup", Boolean.valueOf(jm.isRunSetup()));
      if (jm.getSampleDataFile() != null && !jm.getSampleDataFile().isEmpty()) {
        w.put("sample_data_file", jm.getSampleDataFile());
      }
    }
    if (config.getPhases() != null) {
      Map<String, Object> ph = new LinkedHashMap<String, Object>();
      ph.put("load_duration_sec", Integer.valueOf(config.getPhases().getLoadDurationSec()));
      ph.put("warming_up_sec", Integer.valueOf(config.getPhases().getWarmingUpSec()));
      ph.put("steady_sec", Integer.valueOf(config.getPhases().getSteadySec()));
      w.put("phases", ph);
    }
    if (config.getConnections() != null) {
      w.put("jdbc_endpoint_count", Integer.valueOf(config.getConnections().size()));
    }
    return w;
  }

  private static String summarizeSysbenchMix(SysbenchMixConfig mix) {
    int ins = mix.getInsert();
    int other = mix.getPointSelect() + mix.getSimpleRange() + mix.getSumRange()
        + mix.getOrderRange() + mix.getDistinctRange() + mix.getIndexUpdate()
        + mix.getNonIndexUpdate() + mix.getDelete();
    if (ins > 0 && other == 0) {
      return "insert-only";
    }
    if (ins == 0 && other > 0) {
      return "read/update (no insert)";
    }
    return "mixed OLTP";
  }

  /** steady = rate-limited; stress = unlimited full-speed. */
  private static String testKindFromConfig(ExperimentConfig config) {
    if (config == null || config.getGovernor() == null) {
      return "stress";
    }
    if (config.getGovernor().isEnabled() && config.getGovernor().getTargetTps() > 0) {
      return "steady";
    }
    String driver = config.getDriver() != null ? config.getDriver().getType() : "";
    if ("tpcc".equalsIgnoreCase(driver) && config.getGovernor().isEnabled()) {
      return "steady";
    }
    return "stress";
  }
}
