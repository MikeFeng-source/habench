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

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** Counts successful INSERT row effects for accounting-HA verify (Sysbench / TSBS). */
public final class HaInsertAccounting {
  private static final ConcurrentHashMap<String, AtomicLong> BY_TABLE = new ConcurrentHashMap<String, AtomicLong>();
  private static final AtomicLong TOTAL = new AtomicLong();

  private HaInsertAccounting() {}

  public static void reset() {
    BY_TABLE.clear();
    TOTAL.set(0);
  }

  public static void recordInsert(String table) {
    recordInserts(table, 1L);
  }

  public static void recordInserts(String table, long rows) {
    if (table == null || table.isEmpty() || rows <= 0) {
      return;
    }
    BY_TABLE.computeIfAbsent(table, k -> new AtomicLong()).addAndGet(rows);
    TOTAL.addAndGet(rows);
  }

  public static long totalInserts() {
    return TOTAL.get();
  }

  public static Map<String, Long> snapshotByTable() {
    LinkedHashMap<String, Long> counts = new LinkedHashMap<String, Long>();
    for (Map.Entry<String, AtomicLong> entry : BY_TABLE.entrySet()) {
      counts.put(entry.getKey(), entry.getValue().get());
    }
    return counts;
  }
}
