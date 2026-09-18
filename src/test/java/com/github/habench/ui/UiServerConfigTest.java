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

package com.github.habench.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class UiServerConfigTest {

  @Test
  void loopbackAllowsMissingToken() {
    UiServerConfig cfg = new UiServerConfig("127.0.0.1", 8080, null, null);
    assertTrue(cfg.isLoopbackBind());
    assertFalse(cfg.writeApisRequireToken());
  }

  @Test
  void nonLoopbackRequiresToken() {
    assertThrows(IllegalArgumentException.class,
        () -> new UiServerConfig("0.0.0.0", 8080, null, null));
  }

  @Test
  void nonLoopbackWithTokenOk() {
    UiServerConfig cfg = new UiServerConfig("0.0.0.0", 8080, "secret", null);
    assertFalse(cfg.isLoopbackBind());
    assertTrue(cfg.writeApisRequireToken());
    assertTrue(cfg.tokenMatches("secret"));
    assertFalse(cfg.tokenMatches("wrong"));
  }

  @Test
  void localhostIsLoopback() {
    assertTrue(UiServerConfig.isLoopbackHost("localhost"));
    assertTrue(UiServerConfig.isLoopbackHost("::1"));
    assertFalse(UiServerConfig.isLoopbackHost("0.0.0.0"));
  }
}
