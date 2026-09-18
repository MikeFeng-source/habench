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

import java.util.LinkedHashMap;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.control.experiment.ExperimentPhase;
import com.github.habench.control.preflight.ExperimentPreflightChecker;
import com.github.habench.control.preflight.ExperimentPreflightException;
import com.github.habench.control.orchestrator.ExperimentOrchestrator;
import com.github.habench.control.orchestrator.ExperimentRegistry;
import com.github.habench.control.orchestrator.ExperimentRun;
import com.github.habench.ui.ExperimentStatePublisher;

public final class ExperimentService {
  private static final Logger log = LogManager.getLogger(ExperimentService.class);
  private static final ExperimentService INSTANCE = new ExperimentService();

  private final ExperimentOrchestrator orchestrator = new ExperimentOrchestrator();
  private final Object lock = new Object();
  private volatile boolean running;
  private volatile Thread experimentThread;
  private volatile String lastError;

  private ExperimentService() {}

  public static ExperimentService getInstance() {
    return INSTANCE;
  }

  public Map<String, Object> status() {
    Map<String, Object> status = new LinkedHashMap<String, Object>();
    status.put("running", running);
    if (lastError != null) {
      status.put("last_error", lastError);
    }
    return status;
  }

  public Map<String, Object> start(ExperimentConfig config) {
    synchronized (lock) {
      if (running) {
        Map<String, Object> busy = new LinkedHashMap<String, Object>();
        busy.put("started", false);
        busy.put("error", "another experiment is already running");
        return busy;
      }
      if (config == null || config.getName() == null || config.getName().trim().isEmpty()) {
        Map<String, Object> invalid = new LinkedHashMap<String, Object>();
        invalid.put("started", false);
        invalid.put("error", "experiment.name is required");
        return invalid;
      }
      if (config.getDriver() == null || config.getDriver().getType() == null) {
        Map<String, Object> invalid = new LinkedHashMap<String, Object>();
        invalid.put("started", false);
        invalid.put("error", "experiment.driver.type is required");
        return invalid;
      }

      try {
        ExperimentPreflightChecker.validate(config);
      } catch (ExperimentPreflightException e) {
        Map<String, Object> failed = new LinkedHashMap<String, Object>();
        failed.put("started", false);
        failed.put("error", e.getMessage());
        failed.put("preflight_failures", e.getFailures());
        log.error("Experiment preflight failed ({} issue(s)):", e.getFailures().size());
        for (String failure : e.getFailures()) {
          log.error("  {}", failure);
        }
        return failed;
      }

      running = true;
      lastError = null;
      System.setProperty("habench.externalUi", "true");

      final ExperimentConfig runConfig = config;
      experimentThread = new Thread(new Runnable() {
        @Override
        public void run() {
          try {
            log.info("ExperimentService starting experiment '{}'", runConfig.getName());
            ExperimentRun run = orchestrator.run(runConfig);
            if (run.getPhase() == ExperimentPhase.FAILED) {
              lastError = run.getFailureReason();
              log.error("Experiment '{}' failed: {}", run.getExperimentId(), lastError);
            } else {
              log.info("Experiment '{}' completed", run.getExperimentId());
            }
          } catch (Throwable t) {
            lastError = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
            log.error("ExperimentService error: {}", lastError, t);
            markRunFailed(lastError);
          } finally {
            running = false;
            System.clearProperty("habench.externalUi");
          }
        }
      }, "habench-experiment-ui");
      experimentThread.setDaemon(true);
      experimentThread.start();

      Map<String, Object> ok = new LinkedHashMap<String, Object>();
      ok.put("started", true);
      ok.put("name", config.getName());
      return ok;
    }
  }

  public boolean isRunning() {
    return running;
  }

  private static void markRunFailed(String reason) {
    ExperimentRun run = ExperimentRegistry.getLastRun();
    if (run == null) {
      return;
    }
    if (run.getPhase() != ExperimentPhase.COMPLETED && run.getPhase() != ExperimentPhase.FAILED) {
      run.setFailureReason(reason);
      run.setPhase(ExperimentPhase.FAILED);
      run.addEvent(ExperimentPhase.FAILED, reason);
      ExperimentStatePublisher.publish(run);
    }
  }
}
