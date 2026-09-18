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

package com.github.habench.control.verify;

public final class SnapshotDiff {
  private final String table;
  private final long baselineRows;
  private final long postRows;
  private final long delta;

  public SnapshotDiff(String table, long baselineRows, long postRows) {
    this.table = table;
    this.baselineRows = baselineRows;
    this.postRows = postRows;
    this.delta = postRows - baselineRows;
  }

  public String getTable() {
    return table;
  }

  public long getBaselineRows() {
    return baselineRows;
  }

  public long getPostRows() {
    return postRows;
  }

  public long getDelta() {
    return delta;
  }
}
