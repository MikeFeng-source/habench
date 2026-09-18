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

package com.github.habench.bench.sysbench;

import com.github.habench.control.experiment.SysbenchConfig;
import com.github.habench.control.experiment.SysbenchMixConfig;

public final class SysbenchMixHelper {
  private SysbenchMixHelper() {}

  public static boolean isInsertOnly(SysbenchConfig config) {
    if (config == null) {
      return false;
    }
    SysbenchMixConfig mix = config.getMix() != null ? config.getMix() : new SysbenchMixConfig();
    int insert = Math.max(0, mix.getInsert());
    if (insert == 0) {
      return false;
    }
    int other = mix.getPointSelect() + mix.getSimpleRange() + mix.getSumRange() + mix.getOrderRange()
        + mix.getDistinctRange() + mix.getIndexUpdate() + mix.getNonIndexUpdate() + mix.getDelete();
    return other == 0;
  }
}
