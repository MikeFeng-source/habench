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

package com.github.habench.control.experiment;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ReportConfigTest {
  @AfterEach
  void clearOverrides() {
    System.clearProperty("habench.report.enabled");
    System.clearProperty("habench.report.collectHw");
    System.clearProperty("habench.report.collectHostMetrics");
  }

  @Test
  void defaultsEnabled() {
    ReportConfig cfg = new ReportConfig();
    assertTrue(cfg.isEnabled());
    assertTrue(cfg.isEffectivelyEnabled());
    assertTrue(cfg.isCollectHw());
    assertTrue(cfg.isCollectHostMetrics());
    assertFalse(cfg.isOnFailed());
  }

  @Test
  void systemPropertyOverridesEnabled() {
    ReportConfig cfg = new ReportConfig();
    cfg.setEnabled(true);
    System.setProperty("habench.report.enabled", "false");
    assertFalse(cfg.isEffectivelyEnabled());
    System.setProperty("habench.report.enabled", "true");
    cfg.setEnabled(false);
    assertTrue(cfg.isEffectivelyEnabled());
  }

  @Test
  void systemPropertyOverridesCollectHw() {
    ReportConfig cfg = new ReportConfig();
    System.setProperty("habench.report.collectHw", "1");
    assertTrue(cfg.isEffectivelyCollectHw());
  }

  @Test
  void defaultsCollectHostMetricsOn() {
    ReportConfig cfg = new ReportConfig();
    assertTrue(cfg.isCollectHostMetrics());
    assertTrue(cfg.isEffectivelyCollectHostMetrics());
  }

  @Test
  void systemPropertyOverridesCollectHostMetrics() {
    ReportConfig cfg = new ReportConfig();
    System.setProperty("habench.report.collectHostMetrics", "true");
    assertTrue(cfg.isEffectivelyCollectHostMetrics());
  }
}
