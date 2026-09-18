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

/**
 * One fault-scoped RPO sample: short window around a single inject/recover, not the full
 * experiment duration.
 */
public final class FaultRpoSample {
  private final int cycle;
  private final long baselineRows;
  private final long postRows;
  private final long accountedInserts;
  private final long missingRows;
  private final long absDelta;

  public FaultRpoSample(int cycle, long baselineRows, long postRows, long accountedInserts,
      long missingRows, long absDelta) {
    this.cycle = cycle;
    this.baselineRows = baselineRows;
    this.postRows = postRows;
    this.accountedInserts = accountedInserts;
    this.missingRows = missingRows;
    this.absDelta = absDelta;
  }

  public int getCycle() {
    return cycle;
  }

  public long getBaselineRows() {
    return baselineRows;
  }

  public long getPostRows() {
    return postRows;
  }

  public long getAccountedInserts() {
    return accountedInserts;
  }

  public long getMissingRows() {
    return missingRows;
  }

  public long getAbsDelta() {
    return absDelta;
  }
}
