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

import java.util.ArrayList;
import java.util.List;

public final class VerifyResult {
  private final boolean passed;
  private final String message;
  private final List<SnapshotDiff> diffs = new ArrayList<SnapshotDiff>();
  private final List<InsertTableAudit> insertAudits = new ArrayList<InsertTableAudit>();
  private final long rpoRequests;

  public VerifyResult(boolean passed, String message, long rpoRequests) {
    this.passed = passed;
    this.message = message;
    this.rpoRequests = rpoRequests;
  }

  public boolean isPassed() {
    return passed;
  }

  public String getMessage() {
    return message;
  }

  public List<SnapshotDiff> getDiffs() {
    return diffs;
  }

  public List<InsertTableAudit> getInsertAudits() {
    return insertAudits;
  }

  public void addDiff(SnapshotDiff diff) {
    diffs.add(diff);
  }

  public void addInsertAudit(InsertTableAudit audit) {
    insertAudits.add(audit);
  }

  public long getRpoRequests() {
    return rpoRequests;
  }

  public static final class InsertTableAudit {
    private final String table;
    private final long baselineRows;
    private final long postRows;
    private final long accountedInserts;
    private final long expectedRows;
    private final long delta;

    public InsertTableAudit(String table, long baselineRows, long postRows, long accountedInserts,
        long expectedRows, long delta) {
      this.table = table;
      this.baselineRows = baselineRows;
      this.postRows = postRows;
      this.accountedInserts = accountedInserts;
      this.expectedRows = expectedRows;
      this.delta = delta;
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

    public long getAccountedInserts() {
      return accountedInserts;
    }

    public long getExpectedRows() {
      return expectedRows;
    }

    public long getDelta() {
      return delta;
    }
  }
}
