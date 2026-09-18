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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.github.habench.control.experiment.SysbenchConfig;
import com.github.habench.control.experiment.SysbenchMixConfig;

class SysbenchMixHelperTest {

  @Test
  void detectsInsertOnlyMix() {
    SysbenchConfig config = new SysbenchConfig();
    SysbenchMixConfig mix = new SysbenchMixConfig();
    mix.setPointSelect(0);
    mix.setSimpleRange(0);
    mix.setSumRange(0);
    mix.setOrderRange(0);
    mix.setDistinctRange(0);
    mix.setIndexUpdate(0);
    mix.setNonIndexUpdate(0);
    mix.setDelete(0);
    mix.setInsert(100);
    config.setMix(mix);

    assertTrue(SysbenchMixHelper.isInsertOnly(config));
  }

  @Test
  void rejectsMixedWorkload() {
    SysbenchConfig config = new SysbenchConfig();
    assertFalse(SysbenchMixHelper.isInsertOnly(config));
  }
}
