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

import com.github.habench.control.experiment.TsbsConfig;
import com.github.habench.control.verify.HaInsertAccounting;

/** Maps TSBS cpu-only inserts onto {@link HaInsertAccounting} table keys. */
public final class TsbsAccounting {
  private TsbsAccounting() {}

  /**
   * Primary table name for snapshot / accounting. KaiwuDB / PostgreSQL use
   * {@code db.cpu}; TDengine uses super-table {@code cpu} (after {@code USE db}).
   */
  public static String primaryTable(TsbsConfig cfg) {
    if (cfg == null) {
      return "cpu";
    }
    TsbsTarget target = TsbsTarget.parse(cfg.getTarget());
    if (target == TsbsTarget.TDENGINE) {
      return "cpu";
    }
    if (target == TsbsTarget.IOTDB || target == TsbsTarget.INFLUXDB) {
      return "cpu";
    }
    String db = cfg.getDbName() != null && !cfg.getDbName().isEmpty() ? cfg.getDbName() : "benchmark";
    return db + ".cpu";
  }

  public static void recordInserts(TsbsConfig cfg, long rows) {
    if (rows <= 0) {
      return;
    }
    HaInsertAccounting.recordInserts(primaryTable(cfg), rows);
  }
}
