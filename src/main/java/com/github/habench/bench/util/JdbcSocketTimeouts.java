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

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * JDBC URL helpers for statement/socket timeouts.
 *
 * <p>Workload props often set a short {@code socketTimeout} (30s–120s) suitable for OLTP. TPC-C
 * {@code prepareSchema} DDL (especially {@code bmsql_order_line} PK on large warehouses) can exceed
 * that and abort mid-{@code indexCreates}, leaving data without indexes. Use
 * {@link #forDdl(String)} for connections that only run schema DDL.
 */
public final class JdbcSocketTimeouts {
  /** Unlimited read timeout for MySQL Connector/J ({@code socketTimeout} is milliseconds). */
  public static final String MYSQL_DDL_SOCKET_TIMEOUT_MS = "0";
  /** Unlimited read timeout for PostgreSQL JDBC ({@code socketTimeout} is seconds). */
  public static final String PG_DDL_SOCKET_TIMEOUT_SEC = "0";

  private static final Pattern SOCKET_TIMEOUT =
      Pattern.compile("([?&])socketTimeout=[^&]*", Pattern.CASE_INSENSITIVE);

  private JdbcSocketTimeouts() {}

  /**
   * Rewrite {@code socketTimeout} so long-running TPC-C DDL is not killed by OLTP-oriented props.
   * MySQL/MariaDB/OceanBase-style URLs and PostgreSQL URLs get {@code socketTimeout=0} (no limit).
   * Other URLs are returned unchanged.
   */
  public static String forDdl(String url) {
    if (url == null || url.trim().isEmpty()) {
      return url;
    }
    String u = url.trim();
    String lower = u.toLowerCase(Locale.ROOT);
    if (lower.startsWith("jdbc:mysql:")
        || lower.startsWith("jdbc:mariadb:")
        || lower.contains("jdbc:oceanbase:")) {
      return setSocketTimeout(u, MYSQL_DDL_SOCKET_TIMEOUT_MS);
    }
    if (lower.startsWith("jdbc:postgresql:")) {
      return setSocketTimeout(u, PG_DDL_SOCKET_TIMEOUT_SEC);
    }
    return u;
  }

  static String setSocketTimeout(String url, String value) {
    Matcher m = SOCKET_TIMEOUT.matcher(url);
    if (m.find()) {
      return m.replaceFirst("$1socketTimeout=" + value);
    }
    if (url.contains("?")) {
      return url + "&socketTimeout=" + value;
    }
    return url + "?socketTimeout=" + value;
  }
}
