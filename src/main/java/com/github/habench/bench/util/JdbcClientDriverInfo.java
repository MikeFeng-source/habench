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
import java.sql.DatabaseMetaData;
import java.util.Locale;

/**
 * Resolves the on-classpath JDBC client driver as {@code artifactId-version}
 * (e.g. {@code postgresql-42.7.1}), matching Maven coordinates when possible.
 */
public final class JdbcClientDriverInfo {
  private JdbcClientDriverInfo() {}

  /** Prefer live connection metadata; fall back to classpath package info. */
  public static String resolveLabel(Connection conn, String driverClass, String jdbcUrl) {
    String fromMeta = fromConnection(conn);
    if (fromMeta != null) {
      return fromMeta;
    }
    return resolveLabel(driverClass, jdbcUrl);
  }

  public static String resolveLabel(String driverClass, String jdbcUrl) {
    String artifact = artifactId(driverClass, jdbcUrl);
    String version = versionFromClass(driverClass);
    if (version == null || version.isEmpty()) {
      version = versionFromUrlHint(jdbcUrl);
    }
    if (artifact == null) {
      return version != null ? version : null;
    }
    if (version == null || version.isEmpty()) {
      return artifact;
    }
    return artifact + "-" + version;
  }

  static String fromConnection(Connection conn) {
    if (conn == null) {
      return null;
    }
    try {
      DatabaseMetaData md = conn.getMetaData();
      if (md == null) {
        return null;
      }
      String name = md.getDriverName();
      String version = md.getDriverVersion();
      String artifact = artifactFromDriverName(name);
      if (artifact == null) {
        artifact = artifactId(null, null);
      }
      if (version != null) {
        version = normalizeVersion(version);
      }
      if (artifact != null && version != null && !version.isEmpty()) {
        return artifact + "-" + version;
      }
      if (version != null && !version.isEmpty()) {
        return version;
      }
    } catch (Exception ignored) {
      /* best-effort */
    }
    return null;
  }

  static String artifactId(String driverClass, String jdbcUrl) {
    String cls = driverClass != null ? driverClass.toLowerCase(Locale.ROOT) : "";
    String url = jdbcUrl != null ? jdbcUrl.toLowerCase(Locale.ROOT) : "";
    if (cls.contains("postgresql") || url.startsWith("jdbc:postgresql:")) {
      return "postgresql";
    }
    if (cls.contains("mariadb") || url.startsWith("jdbc:mariadb:")) {
      return "mariadb-java-client";
    }
    if (cls.contains("mysql") || url.startsWith("jdbc:mysql:")) {
      return "mysql-connector-java";
    }
    if (cls.contains("taos") || url.startsWith("jdbc:taos:") || url.startsWith("jdbc:taosws:")) {
      return "taos-jdbcdriver";
    }
    if (cls.contains("oracle") || url.startsWith("jdbc:oracle:")) {
      return "ojdbc8";
    }
    if (cls.contains("sqlserver") || url.startsWith("jdbc:sqlserver:")) {
      return "mssql-jdbc";
    }
    if (cls.contains("db2") || cls.contains("ibm") || url.startsWith("jdbc:db2:")) {
      return "jcc";
    }
    if (cls.contains("firebird") || cls.contains("jaybird") || url.startsWith("jdbc:firebird:")) {
      return "jaybird";
    }
    return null;
  }

  private static String artifactFromDriverName(String driverName) {
    if (driverName == null) {
      return null;
    }
    String n = driverName.toLowerCase(Locale.ROOT);
    if (n.contains("postgresql")) {
      return "postgresql";
    }
    if (n.contains("mariadb")) {
      return "mariadb-java-client";
    }
    if (n.contains("mysql")) {
      return "mysql-connector-java";
    }
    if (n.contains("tdengine") || n.contains("taos")) {
      return "taos-jdbcdriver";
    }
    if (n.contains("oracle")) {
      return "ojdbc8";
    }
    if (n.contains("microsoft") || n.contains("sql server")) {
      return "mssql-jdbc";
    }
    return null;
  }

  static String versionFromClass(String driverClass) {
    if (driverClass == null || driverClass.trim().isEmpty()) {
      return null;
    }
    try {
      Class<?> cls = Class.forName(driverClass.trim());
      Package pkg = cls.getPackage();
      if (pkg != null) {
        String v = pkg.getImplementationVersion();
        if (v != null && !v.trim().isEmpty()) {
          return normalizeVersion(v.trim());
        }
        v = pkg.getSpecificationVersion();
        if (v != null && !v.trim().isEmpty()) {
          return normalizeVersion(v.trim());
        }
      }
    } catch (Throwable ignored) {
      /* driver may not be loadable in UI-only JVM */
    }
    return null;
  }

  private static String versionFromUrlHint(String jdbcUrl) {
    return null;
  }

  /** Strip build suffixes like {@code 42.7.1.jre7} → keep full when useful; trim spaces. */
  static String normalizeVersion(String version) {
    if (version == null) {
      return null;
    }
    String v = version.trim();
    // DatabaseMetaData sometimes returns "42.7.1" or "8.0.23".
    int sp = v.indexOf(' ');
    if (sp > 0) {
      v = v.substring(0, sp);
    }
    return v;
  }
}
