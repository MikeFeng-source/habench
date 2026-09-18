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

package com.github.habench.control.preflight;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Raised when one or more preflight dependency checks fail before an experiment starts. */
public final class ExperimentPreflightException extends Exception {
  private final List<String> failures;

  public ExperimentPreflightException(List<String> failures) {
    super(formatMessage(failures));
    this.failures = new ArrayList<String>(failures);
  }

  public List<String> getFailures() {
    return Collections.unmodifiableList(failures);
  }

  /** Multi-line summary for logs and API error fields. */
  public static String formatMessage(List<String> failures) {
    if (failures == null || failures.isEmpty()) {
      return "preflight failed";
    }
    StringBuilder sb = new StringBuilder();
    sb.append("preflight failed (").append(failures.size()).append(" issue(s)):\n");
    for (int i = 0; i < failures.size(); i++) {
      sb.append(i + 1).append(". ").append(failures.get(i)).append('\n');
    }
    if (sb.charAt(sb.length() - 1) == '\n') {
      sb.setLength(sb.length() - 1);
    }
    return sb.toString();
  }
}
