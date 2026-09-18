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

package com.github.habench.control;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.control.config.ExperimentYamlLoader;
import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.control.experiment.ExperimentPhase;
import com.github.habench.control.orchestrator.ExperimentOrchestrator;
import com.github.habench.control.orchestrator.ExperimentRun;

public final class ExperimentRunner {
  private static final Logger log = LogManager.getLogger(ExperimentRunner.class);

  private final ExperimentOrchestrator orchestrator = new ExperimentOrchestrator();

  public void run(String experimentYamlPath) throws Exception {
    run(ExperimentYamlLoader.load(experimentYamlPath));
  }

  public void run(ExperimentConfig config) throws Exception {
    log.info("Starting orchestrated experiment '{}'", config.getName());
    com.github.habench.ui.ingest.UiIngestClient.maybeStart();
    try {
      ExperimentRun run = orchestrator.run(config);
      if (run.getPhase() == ExperimentPhase.FAILED) {
        throw new IllegalStateException("experiment failed: " + run.getFailureReason());
      }
      log.info("Experiment '{}' finished in phase {}", run.getExperimentId(), run.getPhase());
    } finally {
      com.github.habench.ui.ingest.UiIngestClient.stop();
    }
  }
}
