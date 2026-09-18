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

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.control.experiment.SnapshotConfig;
import com.github.habench.bench.util.JdbcConnectionInfo;
import com.github.habench.bench.util.JdbcConnectionResolver;
import com.github.habench.bench.util.JdbcEndpointManager;

public final class SnapshotService {
  private static final Logger log = LogManager.getLogger(SnapshotService.class);

  public DataSnapshot capture(JdbcEndpointManager manager, SnapshotConfig config) throws Exception {
    try (Connection conn = manager.openConnection()) {
      return capture(conn, config);
    }
  }

  public DataSnapshot capture(JdbcConnectionInfo connInfo, SnapshotConfig config) throws Exception {
    try (Connection conn = JdbcConnectionResolver.open(connInfo)) {
      return capture(conn, config);
    }
  }

  private DataSnapshot capture(Connection conn, SnapshotConfig config) throws Exception {
    Map<String, Long> counts = new LinkedHashMap<String, Long>();
    long ts = System.currentTimeMillis();
    List<String> tables = config.getTables();
    if (tables == null || tables.isEmpty()) {
      return new DataSnapshot(ts, counts);
    }
    for (String table : tables) {
      String sql = "SELECT COUNT(*) FROM " + table;
      try (PreparedStatement ps = conn.prepareStatement(sql);
          ResultSet rs = ps.executeQuery()) {
        rs.next();
        long count = rs.getLong(1);
        counts.put(table, count);
        log.info("Snapshot {} rows={}", table, count);
      }
    }
    return new DataSnapshot(ts, counts);
  }

  public List<SnapshotDiff> diff(DataSnapshot baseline, DataSnapshot post) {
    List<SnapshotDiff> diffs = new ArrayList<SnapshotDiff>();
    for (String table : baseline.getRowCounts().keySet()) {
      long baseRows = baseline.getRowCounts().get(table);
      long postRows = post.getRowCounts().containsKey(table) ? post.getRowCounts().get(table) : 0;
      diffs.add(new SnapshotDiff(table, baseRows, postRows));
    }
    for (String table : post.getRowCounts().keySet()) {
      if (!baseline.getRowCounts().containsKey(table)) {
        diffs.add(new SnapshotDiff(table, 0, post.getRowCounts().get(table)));
      }
    }
    return diffs;
  }

  public long sumAbsDelta(List<SnapshotDiff> diffs) {
    long sum = 0;
    for (SnapshotDiff diff : diffs) {
      sum += Math.abs(diff.getDelta());
    }
    return sum;
  }
}
