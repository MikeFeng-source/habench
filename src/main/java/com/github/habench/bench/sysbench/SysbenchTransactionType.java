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

public enum SysbenchTransactionType {
  POINT_SELECT("point_select"),
  SIMPLE_RANGE("simple_range"),
  SUM_RANGE("sum_range"),
  ORDER_RANGE("order_range"),
  DISTINCT_RANGE("distinct_range"),
  INDEX_UPDATE("index_update"),
  NON_INDEX_UPDATE("non_index_update"),
  DELETE("delete"),
  INSERT("insert");

  private final String id;

  SysbenchTransactionType(String id) {
    this.id = id;
  }

  public String getId() {
    return id;
  }

  public static int[] buildCumulativeWeights(SysbenchConfig config) {
    SysbenchMixConfig mix = config.getMix() != null ? config.getMix() : new SysbenchMixConfig();
    int[] raw = new int[] {
        mix.getPointSelect(),
        mix.getSimpleRange(),
        mix.getSumRange(),
        mix.getOrderRange(),
        mix.getDistinctRange(),
        mix.getIndexUpdate(),
        mix.getNonIndexUpdate(),
        mix.getDelete(),
        mix.getInsert()
    };
    int sum = 0;
    for (int w : raw) {
      sum += Math.max(0, w);
    }
    if (sum <= 0) {
      raw[0] = 1;
      sum = 1;
    }
    int[] cumulative = new int[values().length];
    int acc = 0;
    for (int i = 0; i < values().length; i++) {
      acc += Math.max(0, raw[i]);
      cumulative[i] = acc;
    }
    cumulative[cumulative.length - 1] = sum;
    return cumulative;
  }

  public static SysbenchTransactionType pick(int roll, int[] cumulative) {
    for (int i = 0; i < cumulative.length; i++) {
      if (roll < cumulative[i]) {
        return values()[i];
      }
    }
    return POINT_SELECT;
  }
}
