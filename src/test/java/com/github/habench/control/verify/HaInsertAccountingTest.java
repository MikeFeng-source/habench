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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class HaInsertAccountingTest {

  @AfterEach
  void tearDown() {
    HaInsertAccounting.reset();
  }

  @Test
  void recordsPerTableAndTotal() {
    HaInsertAccounting.recordInsert("sbtest1");
    HaInsertAccounting.recordInsert("sbtest1");
    HaInsertAccounting.recordInsert("sbtest2");

    assertEquals(3, HaInsertAccounting.totalInserts());
    assertEquals(2L, HaInsertAccounting.snapshotByTable().get("sbtest1"));
    assertEquals(1L, HaInsertAccounting.snapshotByTable().get("sbtest2"));
  }

  @Test
  void recordInsertsAddsBatch() {
    HaInsertAccounting.recordInserts("sbtest1", 10);
    HaInsertAccounting.recordInserts("sbtest1", 5);
    assertEquals(15, HaInsertAccounting.totalInserts());
    assertEquals(15L, HaInsertAccounting.snapshotByTable().get("sbtest1"));
  }

  @Test
  void ignoresNullOrEmptyTable() {
    HaInsertAccounting.recordInsert(null);
    HaInsertAccounting.recordInsert("");
    assertEquals(0, HaInsertAccounting.totalInserts());
    assertTrue(HaInsertAccounting.snapshotByTable().isEmpty());
  }

  @Test
  void resetClearsCounters() {
    HaInsertAccounting.recordInsert("sbtest1");
    HaInsertAccounting.reset();
    assertEquals(0, HaInsertAccounting.totalInserts());
    assertTrue(HaInsertAccounting.snapshotByTable().isEmpty());
  }
}
