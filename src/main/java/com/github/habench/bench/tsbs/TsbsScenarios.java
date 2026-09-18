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

/** TSBS cpu-only scale/duration scenarios (Feishu TSBS runbook). */
public enum TsbsScenarios {
  SCENARIO_1(1, 100, "2016-01-01T00:00:00Z", "2016-02-01T00:00:00Z"),
  SCENARIO_2(2, 4_000, "2016-01-01T00:00:00Z", "2016-01-05T00:00:00Z"),
  SCENARIO_3(3, 100_000, "2016-01-01T00:00:00Z", "2016-01-01T03:00:00Z"),
  SCENARIO_4(4, 1_000_000, "2016-01-01T00:00:00Z", "2016-01-01T00:03:00Z");

  private final int id;
  private final int scale;
  private final String timestampStart;
  private final String timestampEnd;

  TsbsScenarios(int id, int scale, String timestampStart, String timestampEnd) {
    this.id = id;
    this.scale = scale;
    this.timestampStart = timestampStart;
    this.timestampEnd = timestampEnd;
  }

  public int id() {
    return id;
  }

  public int scale() {
    return scale;
  }

  public String timestampStart() {
    return timestampStart;
  }

  public String timestampEnd() {
    return timestampEnd;
  }

  public static TsbsScenarios parse(int scenarioId) {
    for (TsbsScenarios scenario : values()) {
      if (scenario.id == scenarioId) {
        return scenario;
      }
    }
    throw new IllegalArgumentException("unsupported TSBS scenario id: " + scenarioId
        + " (supported: 1, 2, 3, 4)");
  }
}
