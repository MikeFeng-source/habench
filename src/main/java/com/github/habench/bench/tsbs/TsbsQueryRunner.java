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

package com.github.habench.bench.tsbs;

import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.bench.tsbs.load.InfluxSqlExecutor;
import com.github.habench.bench.util.JdbcEndpointManager;
import com.github.habench.control.experiment.TsbsConfig;
import com.github.habench.metric.JdbcStatementMetrics;
import com.github.habench.metric.TsbsMetrics;

/**
 * TSBS cpu-only query phase (Java). Supports a Go-tsbs-aligned query suite via
 * {@link TsbsQuerySqlBuilder}, plus optional {@code queryFile} (one SQL statement per line).
 */
public final class TsbsQueryRunner {
  private static final Logger log = LogManager.getLogger(TsbsQueryRunner.class);

  private TsbsQueryRunner() {}

  public static void run(TsbsConfig cfg, JdbcEndpointManager jdbc) throws Exception {
    String table = TsbsAccounting.primaryTable(cfg);
    int count = Math.max(1, cfg.getQueryCount());
    String queryType = cfg.getQueryType() != null ? cfg.getQueryType().trim().toLowerCase() : "";
    List<String> fileSql = loadQueryFile(cfg.getQueryFile());
    log.info("TSBS query phase start type={} count={} table={} queryFileStatements={}",
        queryType, count, table, fileSql.size());
    TsbsMetrics.setPhase("QUERYING");

    long ok = 0;
    long fail = 0;
    long started = System.currentTimeMillis();
    for (int i = 0; i < count; i++) {
      String sql = fileSql.isEmpty()
          ? buildSql(cfg, table, queryType, i)
          : fileSql.get(i % fileSql.size());
      long start = System.nanoTime();
      try {
        if (TsbsTarget.parse(cfg.getTarget()) == TsbsTarget.INFLUXDB) {
          InfluxSqlExecutor.execQuery(jdbc.getEndpoints(), cfg.getDbName(), sql);
        } else {
          try (Connection conn = jdbc.openConnection(); Statement stmt = conn.createStatement()) {
            prepareSession(cfg, stmt);
            try (ResultSet rs = stmt.executeQuery(sql)) {
              if (rs.next()) {
                rs.getObject(1);
              }
            }
          }
        }
        long latencyMs = Math.max(0L, (System.nanoTime() - start) / 1_000_000L);
        JdbcStatementMetrics.record(sql, latencyMs, false, 0);
        ok++;
      } catch (Exception e) {
        long latencyMs = Math.max(0L, (System.nanoTime() - start) / 1_000_000L);
        JdbcStatementMetrics.record(sql, latencyMs, true, 0);
        fail++;
        log.warn("TSBS query failed ({}/{}): {}", i + 1, count, e.getMessage());
        if (fail > Math.max(3, count / 10)) {
          throw new IllegalStateException("TSBS query phase aborted after " + fail + " failures", e);
        }
      }
    }
    long elapsedMs = Math.max(1L, System.currentTimeMillis() - started);
    double qps = ok * 1000.0 / elapsedMs;
    TsbsMetrics.recordQueries(ok, fail, qps);
    TsbsMetrics.setMessage(String.format("queries ok=%d fail=%d qps=%.1f", ok, fail, qps));
    log.info("TSBS query phase done ok={} fail={} qps={}", ok, fail, String.format("%.1f", qps));
  }

  static String buildSql(TsbsConfig cfg, String table, String queryType, int index) {
    return TsbsQuerySqlBuilder.build(cfg, table, queryType, index);
  }

  private static void prepareSession(TsbsConfig cfg, Statement stmt) throws Exception {
    TsbsTarget target = TsbsTarget.parse(cfg.getTarget());
    if (target == TsbsTarget.TDENGINE || target == TsbsTarget.IOTDB) {
      stmt.execute("USE " + cfg.getDbName());
    }
  }

  private static List<String> loadQueryFile(String queryFile) throws Exception {
    List<String> statements = new ArrayList<String>();
    if (queryFile == null || queryFile.trim().isEmpty()) {
      return statements;
    }
    Path path = Paths.get(queryFile.trim());
    if (!Files.isRegularFile(path)) {
      String runDir = System.getProperty("habench.run.dir");
      if (runDir != null && !runDir.isEmpty()) {
        Path inRun = Paths.get(runDir, queryFile.trim());
        if (Files.isRegularFile(inRun)) {
          path = inRun;
        }
      }
    }
    if (!Files.isRegularFile(path)) {
      throw new IllegalArgumentException("TSBS queryFile not found: " + queryFile);
    }
    try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
      String line;
      while ((line = reader.readLine()) != null) {
        String sql = line.trim();
        if (sql.isEmpty() || sql.startsWith("--") || sql.startsWith("#")) {
          continue;
        }
        if (sql.endsWith(";")) {
          sql = sql.substring(0, sql.length() - 1).trim();
        }
        if (!sql.isEmpty()) {
          statements.add(sql);
        }
      }
    }
    if (statements.isEmpty()) {
      throw new IllegalArgumentException("TSBS queryFile has no SQL statements: " + path);
    }
    return statements;
  }
}
