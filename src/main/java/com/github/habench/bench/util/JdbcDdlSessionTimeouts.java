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

package com.github.habench.bench.util;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Raises server-side statement/query timeouts for long TPC-C DDL (indexCreates).
 * JDBC {@code socketTimeout=0} alone is not enough for OceanBase ({@code ob_query_timeout}).
 */
public final class JdbcDdlSessionTimeouts {
  private static final Logger log = LogManager.getLogger(JdbcDdlSessionTimeouts.class);

  /** OceanBase timeouts are in microseconds; 1h = 3_600_000_000. */
  public static final long OB_TIMEOUT_US = 3_600_000_000L;

  private JdbcDdlSessionTimeouts() {}

  public static void apply(Connection conn, String jdbcUrl) {
    if (conn == null || jdbcUrl == null) {
      return;
    }
    String lower = jdbcUrl.toLowerCase(Locale.ROOT);
    try (Statement stmt = conn.createStatement()) {
      if (lower.startsWith("jdbc:mysql:")
          || lower.startsWith("jdbc:mariadb:")
          || lower.contains("jdbc:oceanbase:")
          || lower.contains(":2881/")
          || lower.contains(":2881?")) {
        // OceanBase (MySQL mode) — primary failure mode in lab A4.
        execIgnore(stmt, "SET SESSION ob_query_timeout = " + OB_TIMEOUT_US);
        execIgnore(stmt, "SET SESSION ob_trx_timeout = " + OB_TIMEOUT_US);
        // MySQL 8+ / TiDB: milliseconds; 0 = no limit where supported.
        execIgnore(stmt, "SET SESSION max_execution_time = 0");
        log.info("TPC-C DDL session timeouts applied (MySQL/OB family)");
      } else if (lower.startsWith("jdbc:postgresql:")) {
        execIgnore(stmt, "SET statement_timeout = 0");
        execIgnore(stmt, "SET lock_timeout = 0");
        log.info("TPC-C DDL session timeouts applied (PostgreSQL family)");
      }
    } catch (SQLException e) {
      log.warn("TPC-C DDL session timeout setup skipped: {}", e.getMessage());
    }
  }

  private static void execIgnore(Statement stmt, String sql) {
    try {
      stmt.execute(sql);
    } catch (SQLException e) {
      log.debug("DDL session SQL ignored ({}): {}", sql, e.getMessage());
    }
  }
}
