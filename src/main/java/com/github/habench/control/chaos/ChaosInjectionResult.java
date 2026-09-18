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

package com.github.habench.control.chaos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ChaosInjectionResult {
  private final long injectTs;
  private final String uid;
  private final String scenario;
  private final String command;
  private final boolean success;
  private final String message;
  private final List<ChaosBladeDestroyRef> bladeDestroyRefs;

  public ChaosInjectionResult(long injectTs, String uid, String scenario, String command,
      boolean success, String message) {
    this(injectTs, uid, scenario, command, success, message, null);
  }

  public ChaosInjectionResult(long injectTs, String uid, String scenario, String command,
      boolean success, String message, List<ChaosBladeDestroyRef> bladeDestroyRefs) {
    this.injectTs = injectTs;
    this.uid = uid;
    this.scenario = scenario;
    this.command = command;
    this.success = success;
    this.message = message;
    this.bladeDestroyRefs = bladeDestroyRefs != null
        ? new ArrayList<ChaosBladeDestroyRef>(bladeDestroyRefs)
        : Collections.emptyList();
  }

  public long getInjectTs() {
    return injectTs;
  }

  public String getUid() {
    return uid;
  }

  public String getScenario() {
    return scenario;
  }

  public String getCommand() {
    return command;
  }

  public boolean isSuccess() {
    return success;
  }

  public String getMessage() {
    return message;
  }

  public List<ChaosBladeDestroyRef> getBladeDestroyRefs() {
    return bladeDestroyRefs;
  }
}
