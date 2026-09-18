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

package com.github.habench.bench.tsbs;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.github.habench.metric.TsbsMetrics;

/** Parses TSBS loader periodic CSV and summary lines. */
public final class TsbsStdoutParser {
  private static final Pattern PERIODIC =
      Pattern.compile("^\\d+,([0-9.Ee+\\-]+),[0-9.Ee+\\-]+,[0-9.Ee+\\-]+,([0-9.Ee+\\-]+),[0-9.Ee+\\-]+,[0-9.Ee+\\-]+");
  private static final Pattern ROW_SUMMARY =
      Pattern.compile("loaded ([0-9]+) rows in [0-9.]+sec.*mean rate ([0-9.]+) rows/sec");
  private static final Pattern METRIC_SUMMARY =
      Pattern.compile("loaded ([0-9]+) metrics in [0-9.]+sec.*mean rate ([0-9.]+) metrics/sec");

  private TsbsStdoutParser() {}

  public static void onLine(String line) {
    if (line == null || line.isEmpty()) {
      return;
    }
    if ("time,per. metric/s,metric total,overall metric/s,per. row/s,row total,overall row/s"
        .equals(line)) {
      return;
    }
    Matcher periodic = PERIODIC.matcher(line.trim());
    if (periodic.matches()) {
      double metricRate = Double.parseDouble(periodic.group(1));
      double rowRate = Double.parseDouble(periodic.group(2));
      TsbsMetrics.recordRates(metricRate, rowRate);
      return;
    }
    Matcher rows = ROW_SUMMARY.matcher(line);
    if (rows.find()) {
      TsbsMetrics.recordRows(Long.parseLong(rows.group(1)), Double.parseDouble(rows.group(2)));
      return;
    }
    Matcher metrics = METRIC_SUMMARY.matcher(line);
    if (metrics.find()) {
      TsbsMetrics.recordMetrics(Long.parseLong(metrics.group(1)), Double.parseDouble(metrics.group(2)));
    }
  }
}
