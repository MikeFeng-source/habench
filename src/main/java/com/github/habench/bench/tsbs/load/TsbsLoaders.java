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

package com.github.habench.bench.tsbs.load;

import com.github.habench.bench.tsbs.TsbsTarget;
import com.github.habench.control.experiment.TsbsConfig;

/** Resolves target-specific loaders. */
public final class TsbsLoaders {
  private TsbsLoaders() {}

  public static TsbsLoader resolve(TsbsConfig cfg) {
    TsbsTarget target = TsbsTarget.parse(cfg.getTarget());
    if (target.isKaiwudb()) {
      return new KaiwudbLoader();
    }
    if (target == TsbsTarget.TDENGINE) {
      return new TdengineLoader();
    }
    if (target == TsbsTarget.IOTDB) {
      return new IotdbLoader();
    }
    if (target == TsbsTarget.INFLUXDB) {
      return new InfluxdbLoader();
    }
    if (target == TsbsTarget.POSTGRESQL) {
      return new PostgresLoader();
    }
    throw new IllegalArgumentException("unsupported TSBS target: " + cfg.getTarget());
  }
}
