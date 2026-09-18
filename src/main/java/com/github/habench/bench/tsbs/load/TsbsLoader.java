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

import com.github.habench.bench.util.JdbcEndpointManager;
import com.github.habench.control.experiment.TsbsConfig;

import java.io.File;

/** Loads a TSBS data file into a target database. */
public interface TsbsLoader {
  void load(File dataFile, TsbsConfig cfg, JdbcEndpointManager jdbc, TsbsStopSignal stop)
      throws Exception;
}
