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

package com.github.habench.bench.tpcc;

import java.util.ArrayList;
import java.util.List;

import com.github.habench.control.verify.HaInsertAccounting;

/**
 * Maps committed TPC-C row inserts onto {@link HaInsertAccounting} for accounting-HA verify.
 *
 * <p>Only monotonic growth tables are recorded (exclude {@code bmsql_new_order}, which is
 * deleted by DELIVERY_BG). Pair with snapshot tables:
 * {@code bmsql_history}, {@code bmsql_oorder}, {@code bmsql_order_line}.
 */
public final class TpccAccounting {
  public static final String HISTORY = "bmsql_history";
  public static final String OORDER = "bmsql_oorder";
  public static final String ORDER_LINE = "bmsql_order_line";

  private TpccAccounting() {}

  /** After a committed NEW_ORDER: +1 order, +{@code orderLines} order lines. */
  public static void recordNewOrder(int orderLines) {
    HaInsertAccounting.recordInsert(OORDER);
    if (orderLines > 0) {
      HaInsertAccounting.recordInserts(ORDER_LINE, orderLines);
    }
  }

  /** After a committed PAYMENT: +1 history row. */
  public static void recordPayment() {
    HaInsertAccounting.recordInsert(HISTORY);
  }

  /** Tables safe for TPC-C accounting-HA (monotonic insert growth only). */
  public static List<String> recommendedSnapshotTables() {
    List<String> tables = new ArrayList<String>();
    tables.add(HISTORY);
    tables.add(OORDER);
    tables.add(ORDER_LINE);
    return tables;
  }

  /**
   * Tables whose row counts are not explained by insert accounting alone
   * (updates, deletes, or static dimension tables).
   */
  public static boolean isUnsafeForAccounting(String table) {
    if (table == null || table.isEmpty()) {
      return false;
    }
    String t = table.trim().toLowerCase();
    return "bmsql_new_order".equals(t)
        || "bmsql_warehouse".equals(t)
        || "bmsql_district".equals(t)
        || "bmsql_customer".equals(t)
        || "bmsql_stock".equals(t)
        || "bmsql_item".equals(t);
  }
}
