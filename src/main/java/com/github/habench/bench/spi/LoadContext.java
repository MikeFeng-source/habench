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

package com.github.habench.bench.spi;

import com.github.habench.control.experiment.ExperimentConfig;

public final class LoadContext {
  private final ExperimentConfig experiment;
  private final String propertiesFile;

  public LoadContext(ExperimentConfig experiment, String propertiesFile) {
    this.experiment = experiment;
    this.propertiesFile = propertiesFile;
  }

  public ExperimentConfig getExperiment() {
    return experiment;
  }

  public String getPropertiesFile() {
    return propertiesFile;
  }
}
