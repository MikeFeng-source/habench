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

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Helpers for PostgreSQL/KaiwuDB multi-host JDBC URLs.
 *
 * <pre>
 * jdbc:postgresql://h1:26267,h2:26268,h3:26269/defaultdb?sslmode=disable&amp;loadBalanceHosts=true
 * </pre>
 */
public final class JdbcPostgresqlUrls {
  private static final Pattern PG_URL = Pattern.compile(
      "^(jdbc:postgresql://)([^/?]+)(/[^?]*)?(\\?.*)?$",
      Pattern.CASE_INSENSITIVE);

  private JdbcPostgresqlUrls() {}

  public static boolean isPostgresqlUrl(String url) {
    return url != null && url.toLowerCase(Locale.ROOT).startsWith("jdbc:postgresql:");
  }

  public static boolean isMultiHostUrl(String url) {
    if (!isPostgresqlUrl(url)) {
      return false;
    }
    Matcher m = PG_URL.matcher(url.trim());
    if (!m.matches()) {
      return false;
    }
    return m.group(2).contains(",");
  }

  /** Host:port tokens from a PostgreSQL JDBC URL (preserves order, de-duped). */
  public static List<String> listHosts(String url) {
    if (url == null || url.trim().isEmpty() || !isPostgresqlUrl(url)) {
      return Collections.emptyList();
    }
    try {
      return Collections.unmodifiableList(new ArrayList<String>(parse(url).hosts));
    } catch (IllegalArgumentException e) {
      return Collections.emptyList();
    }
  }

  /**
   * Rewrite a PG JDBC URL to a single host while keeping path and query params.
   * Returns {@code null} when {@code host} is blank or the URL is not PostgreSQL.
   */
  public static String singleHostUrl(String multiHostUrl, String host) {
    if (host == null || host.trim().isEmpty() || !isPostgresqlUrl(multiHostUrl)) {
      return null;
    }
    Parsed parsed = parse(multiHostUrl);
    String path = parsed.path != null ? parsed.path : "/";
    String q = parsed.query.isEmpty() ? "" : ("?" + joinQuery(parsed.query));
    return "jdbc:postgresql://" + host.trim() + path + q;
  }

  /**
   * Merge one or more PostgreSQL JDBC endpoints into a single multi-host URL with HA-oriented
   * query parameters. Non-PG endpoints are left unchanged (returned as-is when alone).
   */
  public static JdbcConnectionInfo mergeToMultiHost(List<JdbcConnectionInfo> endpoints) {
    if (endpoints == null || endpoints.isEmpty()) {
      throw new IllegalArgumentException("endpoints required");
    }
    if (endpoints.size() == 1 && isMultiHostUrl(endpoints.get(0).getUrl())) {
      return withHaParams(endpoints.get(0));
    }
    LinkedHashSet<String> hosts = new LinkedHashSet<String>();
    String databasePath = null;
    Map<String, String> query = new LinkedHashMap<String, String>();
    JdbcConnectionInfo first = endpoints.get(0);
    for (JdbcConnectionInfo ep : endpoints) {
      if (!isPostgresqlUrl(ep.getUrl())) {
        throw new IllegalArgumentException(
            "multi-host merge requires postgresql JDBC URLs, got: " + ep.getUrl());
      }
      Parsed parsed = parse(ep.getUrl());
      hosts.addAll(parsed.hosts);
      if (databasePath == null && parsed.path != null) {
        databasePath = parsed.path;
      }
      for (Map.Entry<String, String> e : parsed.query.entrySet()) {
        if (!query.containsKey(e.getKey())) {
          query.put(e.getKey(), e.getValue());
        }
      }
    }
    putDefault(query, "sslmode", "disable");
    putDefault(query, "loadBalanceHosts", "true");
    putDefault(query, "targetServerType", "any");
    putDefault(query, "connectTimeout", "2");
    putDefault(query, "loginTimeout", "2");
    putDefault(query, "socketTimeout", "30");
    putDefault(query, "hostRecheckSeconds", "10");

    StringBuilder hostPart = new StringBuilder();
    for (String host : hosts) {
      if (hostPart.length() > 0) {
        hostPart.append(',');
      }
      hostPart.append(host);
    }
    String path = databasePath != null ? databasePath : "/";
    String url = "jdbc:postgresql://" + hostPart + path + "?" + joinQuery(query);
    String name = first.getName() != null && !first.getName().isEmpty()
        ? first.getName() : "cluster";
    if (endpoints.size() > 1 && !"cluster".equals(name) && !name.contains("cluster")) {
      name = "cluster";
    }
    return new JdbcConnectionInfo(
        name,
        first.getDriverClass() != null ? first.getDriverClass() : "org.postgresql.Driver",
        url,
        first.getUser(),
        first.getPassword(),
        "primary",
        "on-error");
  }

  /** Ensure reconnect-friendly timeout / load-balance params are present. */
  public static JdbcConnectionInfo withHaParams(JdbcConnectionInfo info) {
    if (!isPostgresqlUrl(info.getUrl())) {
      return info;
    }
    Parsed parsed = parse(info.getUrl());
    putDefault(parsed.query, "sslmode", "disable");
    putDefault(parsed.query, "loadBalanceHosts", "true");
    putDefault(parsed.query, "targetServerType", "any");
    putDefault(parsed.query, "connectTimeout", "2");
    putDefault(parsed.query, "loginTimeout", "2");
    putDefault(parsed.query, "socketTimeout", "30");
    putDefault(parsed.query, "hostRecheckSeconds", "10");
    String path = parsed.path != null ? parsed.path : "/";
    String hostPart = String.join(",", parsed.hosts);
    String url = "jdbc:postgresql://" + hostPart + path + "?" + joinQuery(parsed.query);
    return new JdbcConnectionInfo(
        info.getName(),
        info.getDriverClass(),
        url,
        info.getUser(),
        info.getPassword(),
        info.getRole(),
        info.getFailover());
  }

  private static void putDefault(Map<String, String> query, String key, String value) {
    String existing = query.get(key);
    if (existing == null || existing.isEmpty()) {
      // case-insensitive presence
      for (String k : query.keySet()) {
        if (k.equalsIgnoreCase(key)) {
          return;
        }
      }
      query.put(key, value);
    }
  }

  private static String joinQuery(Map<String, String> query) {
    StringBuilder sb = new StringBuilder();
    for (Map.Entry<String, String> e : query.entrySet()) {
      if (sb.length() > 0) {
        sb.append('&');
      }
      sb.append(e.getKey()).append('=').append(e.getValue());
    }
    return sb.toString();
  }

  private static Parsed parse(String url) {
    Matcher m = PG_URL.matcher(url.trim());
    if (!m.matches()) {
      throw new IllegalArgumentException("unrecognized postgresql JDBC URL: " + url);
    }
    Parsed parsed = new Parsed();
    String[] hostParts = m.group(2).split(",");
    for (String part : hostParts) {
      String trimmed = part.trim();
      if (!trimmed.isEmpty()) {
        parsed.hosts.add(trimmed);
      }
    }
    parsed.path = m.group(3);
    String q = m.group(4);
    if (q != null && q.length() > 1) {
      String[] pairs = q.substring(1).split("&");
      for (String pair : pairs) {
        if (pair.isEmpty()) {
          continue;
        }
        int eq = pair.indexOf('=');
        if (eq <= 0) {
          parsed.query.put(pair, "");
        } else {
          parsed.query.put(pair.substring(0, eq), pair.substring(eq + 1));
        }
      }
    }
    return parsed;
  }

  private static final class Parsed {
    final List<String> hosts = new ArrayList<String>();
    String path;
    final Map<String, String> query = new LinkedHashMap<String, String>();
  }
}
