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
import com.github.habench.bench.util.JdbcConnectionErrors;
import com.github.habench.bench.util.JdbcConnectionInfo;
import com.github.habench.bench.util.JdbcConnectionResolver;
import com.github.habench.bench.util.JdbcEndpointManager;

public final class SnapshotService {
  private static final Logger log = LogManager.getLogger(SnapshotService.class);
  /** RPO COUNT can run under load / large tables; retry transient IO. */
  private static final int CAPTURE_ATTEMPTS = 5;
  private static final long RETRY_BACKOFF_MS = 1_000L;

  public DataSnapshot capture(JdbcEndpointManager manager, SnapshotConfig config) throws Exception {
    Exception last = null;
    int failedIndex = -1;
    for (int attempt = 1; attempt <= CAPTURE_ATTEMPTS; attempt++) {
      JdbcEndpointManager.Opened opened = null;
      try {
        opened = attempt == 1
            ? manager.openConnectionTracked(0)
            : manager.reconnectTracked(failedIndex, attempt);
        failedIndex = opened.endpointIndex;
        return capture(opened.connection, config);
      } catch (Exception e) {
        last = e;
        failedIndex = opened != null ? opened.endpointIndex : failedIndex;
        boolean retryable = JdbcConnectionErrors.isConnectionError(e);
        log.warn("Snapshot capture attempt {}/{} failed (retryable={}): {}",
            attempt, CAPTURE_ATTEMPTS, retryable, shortMsg(e));
        if (!retryable || attempt >= CAPTURE_ATTEMPTS) {
          throw e;
        }
        Thread.sleep(RETRY_BACKOFF_MS * attempt);
      } finally {
        if (opened != null) {
          JdbcEndpointManager.closeQuietly(opened.connection);
        }
      }
    }
    throw last != null ? last : new IllegalStateException("snapshot capture failed");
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
      long started = System.currentTimeMillis();
      try (PreparedStatement ps = conn.prepareStatement(sql);
          ResultSet rs = ps.executeQuery()) {
        rs.next();
        long count = rs.getLong(1);
        counts.put(table, count);
        log.info("Snapshot {} rows={} ({}ms)", table, count, System.currentTimeMillis() - started);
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

  private static String shortMsg(Throwable t) {
    if (t == null) {
      return "";
    }
    String m = t.getMessage();
    if (m == null || m.isEmpty()) {
      return t.getClass().getSimpleName();
    }
    return m.length() > 240 ? m.substring(0, 240) + "…" : m;
  }
}
