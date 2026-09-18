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

import java.util.ArrayList;
import java.util.List;

public class SnapshotConfig {
  private boolean enabled = true;
  private List<String> tables = defaultTables();

  private static List<String> defaultTables() {
    List<String> tables = new ArrayList<String>();
    tables.add("bmsql_warehouse");
    tables.add("bmsql_district");
    tables.add("bmsql_customer");
    tables.add("bmsql_history");
    tables.add("bmsql_new_order");
    tables.add("bmsql_oorder");
    tables.add("bmsql_order_line");
    tables.add("bmsql_stock");
    return tables;
  }

  public boolean isEnabled() {
    return enabled;
  }

  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  public List<String> getTables() {
    return tables;
  }

  public void setTables(List<String> tables) {
    this.tables = tables;
  }
}
