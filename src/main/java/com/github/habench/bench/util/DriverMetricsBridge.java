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

package com.github.habench.bench.util;

import java.util.Map;

import com.github.habench.bench.jmeter.JMeterScenes;
import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.metric.BenchmarkMetrics;
import com.github.habench.metric.JmeterMetrics;
import com.github.habench.metric.TpccMetrics;
import com.github.habench.metric.TsbsMetrics;

public final class DriverMetricsBridge {
  private DriverMetricsBridge() {}

  public static Map<String, Object> snapshot(ExperimentConfig config) {
    if (isSysbench(config)) {
      return JdbcDriverMetrics.snapshot();
    }
    if (isTsbs(config)) {
      return TsbsMetrics.snapshot();
    }
    if (isJmeter(config)) {
      return JmeterMetrics.snapshot();
    }
    return TpccMetrics.snapshot();
  }

  public static Map<String, Object> snapshot() {
    if ("sysbench".equalsIgnoreCase(JdbcDriverMetrics.getDriverId())) {
      return JdbcDriverMetrics.snapshot();
    }
    if (BenchmarkMetrics.getMode() == BenchmarkMetrics.Mode.JMETER) {
      return JmeterMetrics.snapshot();
    }
    String phase = TsbsMetrics.getPhase();
    if (phase != null && !"INIT".equals(phase) && BenchmarkMetrics.getMode() == BenchmarkMetrics.Mode.TSBS) {
      return TsbsMetrics.snapshot();
    }
    return TpccMetrics.snapshot();
  }

  public static boolean isSysbench(ExperimentConfig config) {
    return config != null && config.getDriver() != null
        && "sysbench".equalsIgnoreCase(config.getDriver().getType());
  }

  public static boolean isTsbs(ExperimentConfig config) {
    return config != null && config.getDriver() != null
        && "tsbs".equalsIgnoreCase(config.getDriver().getType());
  }

  public static boolean isJmeter(ExperimentConfig config) {
    return config != null && config.getDriver() != null
        && JMeterScenes.isJmeterScene(config.getDriver().getType());
  }
}
