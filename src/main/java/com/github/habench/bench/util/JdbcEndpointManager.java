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
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.atomic.AtomicLongArray;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Opens JDBC connections across multiple endpoints with load-balancing and failover.
 * Supports a single PostgreSQL multi-host URL ({@link Strategy#MULTI_HOST}) where the
 * driver selects live hosts on connect/reconnect.
 *
 * <p>Blacklisting is only applied after a <b>client-observed</b> connect/IO failure
 * ({@link #reconnectTracked}), not from chaos inject host identity. Multi-host URLs are
 * never rewritten to hide killed nodes — that would give the load generator an oracle.
 */
public final class JdbcEndpointManager {
  private static final Logger log = LogManager.getLogger(JdbcEndpointManager.class);
  /** Legacy alias; prefer {@link #CONNECT_FAIL_BLACKLIST_TTL_MS} for error-driven skips. */
  public static final long DEFAULT_BLACKLIST_TTL_MS = 120_000L;
  /** How long to skip an endpoint after a connect/IO failure the client actually saw. */
  public static final long CONNECT_FAIL_BLACKLIST_TTL_MS = 8_000L;

  public enum Strategy {
    FAILOVER,
    ROUND_ROBIN,
    RANDOM,
    /** One PostgreSQL multi-host URL; host failover handled by the JDBC driver. */
    MULTI_HOST;

    public static Strategy parse(String raw) {
      if (raw == null || raw.trim().isEmpty()) {
        return FAILOVER;
      }
      String value = raw.trim().toLowerCase().replace('_', '-');
      if ("round-robin".equals(value) || "roundrobin".equals(value)) {
        return ROUND_ROBIN;
      }
      if ("random".equals(value)) {
        return RANDOM;
      }
      if ("multi-host".equals(value) || "jdbc-multi-host".equals(value)
          || "driver".equals(value) || "jdbc".equals(value)) {
        return MULTI_HOST;
      }
      return FAILOVER;
    }
  }

  /** Connection plus the endpoint index that was used. */
  public static final class Opened {
    public final Connection connection;
    public final int endpointIndex;

    public Opened(Connection connection, int endpointIndex) {
      this.connection = connection;
      this.endpointIndex = endpointIndex;
    }
  }

  private final List<JdbcConnectionInfo> endpoints;
  private final Strategy strategy;
  private final int retries;
  private final int retryDelayMs;
  private final AtomicLongArray blacklistedUntilMs;
  /** Open JDBC connections currently held per discrete endpoint index. */
  private final AtomicIntegerArray openConnections;
  private final ConcurrentHashMap<Connection, Integer> connectionEndpoint =
      new ConcurrentHashMap<Connection, Integer>();
  /** Physical host:port for each open connection (multi-host URL breakdown). */
  private final ConcurrentHashMap<Connection, String> connectionHost =
      new ConcurrentHashMap<Connection, String>();
  private final ConcurrentHashMap<String, AtomicInteger> openByHost =
      new ConcurrentHashMap<String, AtomicInteger>();

  /** Manager used for open-connection accounting in {@link #closeQuietly}. */
  private static volatile JdbcEndpointManager tracking;

  public JdbcEndpointManager(List<JdbcConnectionInfo> endpoints, Strategy strategy, int retries,
      int retryDelayMs) {
    if (endpoints == null || endpoints.isEmpty()) {
      throw new IllegalArgumentException("at least one JDBC endpoint is required");
    }
    this.endpoints = Collections.unmodifiableList(new ArrayList<JdbcConnectionInfo>(endpoints));
    this.strategy = strategy != null ? strategy : Strategy.FAILOVER;
    this.retries = Math.max(1, retries);
    this.retryDelayMs = Math.max(0, retryDelayMs);
    this.blacklistedUntilMs = new AtomicLongArray(this.endpoints.size());
    this.openConnections = new AtomicIntegerArray(this.endpoints.size());
  }

  /** Register this manager for open/close connection accounting (call when load starts). */
  public void bindTracking() {
    tracking = this;
  }

  public static void clearTracking() {
    tracking = null;
  }

  public static JdbcEndpointManager trackingManager() {
    return tracking;
  }

  /** Current open connection count per endpoint (same order as {@link #getEndpoints()}). */
  public int[] openConnectionCounts() {
    int[] counts = new int[openConnections.length()];
    for (int i = 0; i < counts.length; i++) {
      counts[i] = openConnections.get(i);
    }
    return counts;
  }

  /**
   * Open connections keyed by physical {@code host:port} (or endpoint label). Used to break down
   * PostgreSQL multi-host URLs in the UI.
   */
  public Map<String, Integer> openConnectionCountsByHost() {
    LinkedHashMap<String, Integer> out = new LinkedHashMap<String, Integer>();
    for (Map.Entry<String, AtomicInteger> e : openByHost.entrySet()) {
      out.put(e.getKey(), Integer.valueOf(e.getValue().get()));
    }
    return out;
  }

  /**
   * Stop counting connections whose TCP peer matches {@code hostToken} (e.g. after HA kill).
   * Does not close the {@link Connection} objects — workers still own them and will
   * {@link #closeQuietly} / reconnect on the next SQL error.
   *
   * @return number of connections dropped from Open Total accounting
   */
  public int abandonHostAccounting(String hostToken) {
    if (hostToken == null || hostToken.trim().isEmpty()) {
      return 0;
    }
    String token = hostToken.trim().toLowerCase();
    int dropped = 0;
    for (Map.Entry<Connection, String> e :
        new ArrayList<Map.Entry<Connection, String>>(connectionHost.entrySet())) {
      String host = e.getValue();
      if (host == null) {
        continue;
      }
      String h = host.toLowerCase();
      if (h.equals(token) || h.startsWith(token + ":") || h.contains(token)) {
        release(e.getKey());
        dropped++;
      }
    }
    if (dropped > 0) {
      log.info("JDBC Open Total: abandoned {} connection(s) on host token '{}'", dropped, hostToken);
    }
    return dropped;
  }

  /**
   * Drop accounting for connections already closed by the driver/server (HA kill / TCP reset).
   * Safe to call on the metrics path; does not close live sessions.
   */
  public int reapUnusableConnections() {
    int dropped = 0;
    for (Connection conn : new ArrayList<Connection>(connectionEndpoint.keySet())) {
      if (!looksUsable(conn)) {
        release(conn);
        dropped++;
      }
    }
    return dropped;
  }

  private static boolean looksUsable(Connection conn) {
    if (conn == null) {
      return false;
    }
    try {
      if (conn.isClosed()) {
        return false;
      }
    } catch (Exception e) {
      return false;
    }
    try {
      org.postgresql.core.BaseConnection base =
          conn.unwrap(org.postgresql.core.BaseConnection.class);
      if (base != null && base.getQueryExecutor() != null && base.getQueryExecutor().isClosed()) {
        return false;
      }
    } catch (Throwable ignored) {
      /* not a PG connection or unwrap unsupported */
    }
    return true;
  }

  /** Test helper: register a connection under a physical host label without opening JDBC. */
  void forceTrackForTest(Connection conn, int endpointIndex, String hostLabel) {
    if (conn == null || endpointIndex < 0 || endpointIndex >= openConnections.length()) {
      return;
    }
    Integer prev = connectionEndpoint.put(conn, Integer.valueOf(endpointIndex));
    if (prev == null) {
      openConnections.incrementAndGet(endpointIndex);
    }
    String host = hostLabel != null && !hostLabel.isEmpty() ? hostLabel : "unknown";
    String prevHost = connectionHost.put(conn, host);
    if (prevHost == null) {
      incrementHostOpen(host);
    }
  }

  public boolean isBlacklisted(int index) {
    if (index < 0 || index >= blacklistedUntilMs.length()) {
      return false;
    }
    return blacklistedUntilMs.get(index) > System.currentTimeMillis();
  }

  public List<JdbcConnectionInfo> getEndpoints() {
    return endpoints;
  }

  public Strategy getStrategy() {
    return strategy;
  }

  public boolean isDriverMultiHost() {
    return strategy == Strategy.MULTI_HOST
        || (endpoints.size() == 1 && JdbcPostgresqlUrls.isMultiHostUrl(endpoints.get(0).getUrl()));
  }

  public JdbcConnectionInfo primaryEndpoint() {
    return endpoints.get(0);
  }

  /** Temporarily skip an endpoint after a client-observed connection loss. */
  public void markFailed(int index, long ttlMs) {
    if (index < 0 || index >= endpoints.size()) {
      return;
    }
    long until = System.currentTimeMillis() + Math.max(1_000L, ttlMs);
    blacklistedUntilMs.set(index, until);
    log.info("JDBC endpoint [{}] {} blacklisted for {}ms", index, label(endpoints.get(index)),
        Math.max(1_000L, ttlMs));
  }

  /**
   * Blacklist every discrete endpoint whose JDBC URL contains {@code hostToken}.
   * No-op for multi-host URLs (driver picks hosts; we must not rewrite the URL).
   */
  public int markFailedHost(String hostToken, long ttlMs) {
    if (hostToken == null || hostToken.trim().isEmpty() || isDriverMultiHost()) {
      return 0;
    }
    String token = hostToken.trim();
    int marked = 0;
    for (int i = 0; i < endpoints.size(); i++) {
      String url = endpoints.get(i).getUrl();
      if (url != null && url.contains(token)) {
        markFailed(i, ttlMs);
        marked++;
      }
    }
    return marked;
  }

  public void clearFailures() {
    for (int i = 0; i < blacklistedUntilMs.length(); i++) {
      blacklistedUntilMs.set(i, 0L);
    }
  }

  /** Opens a connection using the configured strategy; tries other endpoints on failure. */
  public Connection openConnection() throws Exception {
    return openConnectionTracked(0).connection;
  }

  /**
   * Opens a connection with an affinity key (e.g. worker id) for round-robin distribution.
   */
  public Connection openConnection(int affinityKey) throws Exception {
    return openConnectionTracked(affinityKey).connection;
  }

  public Opened openConnectionTracked(int affinityKey) throws Exception {
    int start = pickStartIndex(affinityKey);
    return openWithRotation(start, true);
  }

  /**
   * Reconnect after a broken connection. For multi-host URLs, reopens the same URL so the
   * driver can pick a live host. For multi-endpoint lists, starts after {@code failedIndex}
   * and applies a short client-observed blacklist.
   */
  public Connection reconnect(int failedIndex, int affinityKey) throws Exception {
    return reconnectTracked(failedIndex, affinityKey).connection;
  }

  public Opened reconnectTracked(int failedIndex, int affinityKey) throws Exception {
    if (failedIndex >= 0 && !isDriverMultiHost()) {
      markFailed(failedIndex, CONNECT_FAIL_BLACKLIST_TTL_MS);
    }
    if (isDriverMultiHost()) {
      return openWithRotation(0, true);
    }
    int start = failedIndex >= 0 ? (failedIndex + 1) % endpoints.size() : pickStartIndex(affinityKey);
    return openWithRotation(start, true);
  }

  public static void closeQuietly(Connection conn) {
    if (conn == null) {
      return;
    }
    JdbcEndpointManager tracker = tracking;
    if (tracker != null) {
      tracker.release(conn);
    }
    try {
      conn.close();
    } catch (Exception ignored) {
      /* ignore */
    }
  }

  private void trackOpen(Connection conn, int endpointIndex) {
    if (conn == null || endpointIndex < 0 || endpointIndex >= openConnections.length()) {
      return;
    }
    Integer prev = connectionEndpoint.put(conn, Integer.valueOf(endpointIndex));
    if (prev == null) {
      openConnections.incrementAndGet(endpointIndex);
    }
    JdbcConnectionInfo endpoint = endpoints.get(endpointIndex);
    String host = resolvePhysicalHost(conn, endpoint);
    String prevHost = connectionHost.put(conn, host);
    if (prevHost == null) {
      incrementHostOpen(host);
    }
  }

  private void release(Connection conn) {
    Integer idx = connectionEndpoint.remove(conn);
    if (idx != null) {
      int i = idx.intValue();
      if (i >= 0 && i < openConnections.length()) {
        decrementAtLeastZero(openConnections, i);
      }
    }
    String host = connectionHost.remove(conn);
    if (host != null) {
      AtomicInteger counter = openByHost.get(host);
      if (counter != null) {
        int next;
        do {
          int cur = counter.get();
          next = Math.max(0, cur - 1);
          if (counter.compareAndSet(cur, next)) {
            break;
          }
        } while (true);
      }
    }
  }

  private void incrementHostOpen(String host) {
    AtomicInteger existing = openByHost.get(host);
    if (existing != null) {
      existing.incrementAndGet();
      return;
    }
    AtomicInteger created = new AtomicInteger(1);
    AtomicInteger raced = openByHost.putIfAbsent(host, created);
    if (raced != null) {
      raced.incrementAndGet();
    }
  }

  private static void decrementAtLeastZero(AtomicIntegerArray arr, int index) {
    for (;;) {
      int cur = arr.get(index);
      int next = Math.max(0, cur - 1);
      if (arr.compareAndSet(index, cur, next)) {
        return;
      }
    }
  }

  /**
   * Resolve the physical {@code host:port} a connection landed on.
   * Prefer JDBC driver {@code HostSpec} (works with multi-host + loadBalanceHosts).
   * KaiwuDB/CRDB often return useless {@code inet_server_addr()='::/0'}, so SQL is fallback only.
   */
  private static String resolvePhysicalHost(Connection conn, JdbcConnectionInfo endpoint) {
    List<String> configured = JdbcPostgresqlUrls.listHosts(endpoint.getUrl());
    if (configured.size() <= 1 && !JdbcPostgresqlUrls.isMultiHostUrl(endpoint.getUrl())) {
      if (!configured.isEmpty()) {
        return configured.get(0);
      }
      String name = endpoint.getName();
      return name != null && !name.isEmpty() ? name : "ep";
    }

    String fromDriver = hostSpecFromPgConnection(conn);
    if (fromDriver != null) {
      String matched = matchConfiguredHost(configured, fromDriver, hostOnly(fromDriver), portOf(fromDriver));
      if (matched != null) {
        return matched;
      }
      if (!isBogusHost(fromDriver)) {
        return fromDriver;
      }
    }

    try (Statement st = conn.createStatement();
        ResultSet rs = st.executeQuery(
            "SELECT inet_server_addr()::text AS a, inet_server_port() AS p")) {
      if (rs.next()) {
        String addr = rs.getString("a");
        int port = rs.getInt("p");
        boolean portWasNull = rs.wasNull();
        if (addr != null && !addr.isEmpty() && !isBogusHost(addr)) {
          String candidate = (!portWasNull && port > 0) ? (addr + ":" + port) : addr;
          if (!isBogusHost(candidate)) {
            String matched = matchConfiguredHost(configured, candidate, addr,
                portWasNull ? -1 : port);
            if (matched != null) {
              return matched;
            }
            return candidate;
          }
        }
      }
    } catch (Exception e) {
      log.debug("resolvePhysicalHost inet_server_* failed: {}", e.getMessage());
    }

    // Last resort: keep a stable label for accounting (better than "::/0").
    if (!configured.isEmpty()) {
      log.debug("resolvePhysicalHost falling back to first configured host {}", configured.get(0));
      return configured.get(0);
    }
    return "unknown";
  }

  /** PG JDBC reports the TCP peer chosen after multi-host load balancing. */
  private static String hostSpecFromPgConnection(Connection conn) {
    if (conn == null) {
      return null;
    }
    try {
      org.postgresql.core.BaseConnection base =
          conn.unwrap(org.postgresql.core.BaseConnection.class);
      if (base == null) {
        return null;
      }
      org.postgresql.util.HostSpec spec = base.getQueryExecutor().getHostSpec();
      if (spec == null) {
        return null;
      }
      String host = spec.getHost();
      int port = spec.getPort();
      if (host == null || host.isEmpty() || isBogusHost(host)) {
        return null;
      }
      return port > 0 ? (host + ":" + port) : host;
    } catch (Throwable t) {
      log.debug("hostSpecFromPgConnection unavailable: {}", t.getMessage());
      return null;
    }
  }

  private static boolean isBogusHost(String hostOrAddr) {
    if (hostOrAddr == null) {
      return true;
    }
    String h = hostOrAddr.trim().toLowerCase();
    if (h.isEmpty()) {
      return true;
    }
    // KaiwuDB/CRDB often advertise inet_server_addr as IPv6 unspecified.
    if ("::/0".equals(h) || "::".equals(h) || "0.0.0.0".equals(h) || "0.0.0.0:0".equals(h)
        || h.startsWith("::/0") || h.endsWith(":0") && h.contains("::")) {
      return true;
    }
    return false;
  }

  private static String hostOnly(String hostPort) {
    if (hostPort == null) {
      return "";
    }
    int colon = hostPort.lastIndexOf(':');
    if (colon <= 0) {
      return hostPort;
    }
    // Avoid splitting IPv6 without brackets; our configured hosts are IPv4:port.
    if (hostPort.indexOf(':') != colon) {
      return hostPort;
    }
    return hostPort.substring(0, colon);
  }

  private static int portOf(String hostPort) {
    if (hostPort == null) {
      return -1;
    }
    int colon = hostPort.lastIndexOf(':');
    if (colon <= 0 || hostPort.indexOf(':') != colon) {
      return -1;
    }
    try {
      return Integer.parseInt(hostPort.substring(colon + 1));
    } catch (NumberFormatException e) {
      return -1;
    }
  }

  private static String matchConfiguredHost(
      List<String> configured, String candidate, String addr, int port) {
    if (configured == null || configured.isEmpty()) {
      return null;
    }
    for (String host : configured) {
      if (host.equalsIgnoreCase(candidate)) {
        return host;
      }
    }
    if (addr != null && !addr.isEmpty() && !isBogusHost(addr)) {
      for (String host : configured) {
        if (host.equalsIgnoreCase(addr) || host.startsWith(addr + ":")) {
          return host;
        }
        if (port > 0 && host.endsWith(":" + port)
            && (host.startsWith(addr + ":") || host.contains(addr))) {
          return host;
        }
      }
    }
    if (port > 0) {
      for (String host : configured) {
        if (host.endsWith(":" + port)) {
          return host;
        }
      }
    }
    return null;
  }

  private Opened openWithRotation(int startIndex, boolean allowFailover) throws Exception {
    Exception last = null;
    long now = System.currentTimeMillis();
    for (int round = 0; round < retries; round++) {
      // Skip recently failed endpoints first; only the last round retries them
      // (reduces thundering-herd connect storms without hiding dead hosts).
      int passes = (round + 1 >= retries) ? 2 : 1;
      for (int pass = 0; pass < passes; pass++) {
        boolean skipBlacklisted = pass == 0;
        for (int offset = 0; offset < endpoints.size(); offset++) {
          int index = (startIndex + offset) % endpoints.size();
          JdbcConnectionInfo endpoint = endpoints.get(index);
          if (!allowFailover && offset > 0) {
            break;
          }
          if (offset > 0 && !endpoint.isFailoverEnabled()) {
            continue;
          }
          if (skipBlacklisted && blacklistedUntilMs.get(index) > now) {
            continue;
          }
          try {
            Connection conn = openSingle(endpoint);
            trackOpen(conn, index);
            log.debug("JDBC connected [{}] {} ({})", index, label(endpoint), endpoint.getUrl());
            return new Opened(conn, index);
          } catch (Exception e) {
            last = e;
            if (isDriverMultiHost() && JdbcPostgresqlUrls.isMultiHostUrl(endpoint.getUrl())) {
              Opened fallback = tryMultiHostSingleFallbacks(endpoint, index);
              if (fallback != null) {
                return fallback;
              }
            } else {
              markFailed(index, CONNECT_FAIL_BLACKLIST_TTL_MS);
            }
            log.warn("JDBC connect failed [{}] {} ({}): {}", index, label(endpoint),
                endpoint.getUrl(), e.getMessage());
          }
        }
      }
      if (round + 1 < retries && retryDelayMs > 0) {
        Thread.sleep(retryDelayMs);
      }
      now = System.currentTimeMillis();
    }
    throw new IllegalStateException(
        "JDBC connect failed after " + retries + " round(s) across " + endpoints.size()
            + " endpoint(s)",
        last);
  }

  private int pickStartIndex(int affinityKey) {
    switch (strategy) {
      case ROUND_ROBIN:
        return Math.floorMod(affinityKey, endpoints.size());
      case RANDOM:
        return ThreadLocalRandom.current().nextInt(endpoints.size());
      case MULTI_HOST:
        return 0;
      case FAILOVER:
      default:
        for (int i = 0; i < endpoints.size(); i++) {
          if (endpoints.get(i).isPrimaryRole()) {
            return i;
          }
        }
        return 0;
    }
  }

  private static Connection openSingle(JdbcConnectionInfo info) throws Exception {
    Class.forName(info.getDriverClass());
    return DriverManager.getConnection(info.getUrl(), info.getUser(), info.getPassword());
  }

  /**
   * When the multi-host URL fails as a whole (common if the first host is dead and the driver
   * times out), try each configured host as a single-host URL so remaining nodes stay usable.
   */
  private Opened tryMultiHostSingleFallbacks(JdbcConnectionInfo endpoint, int index) {
    List<String> hosts = JdbcPostgresqlUrls.listHosts(endpoint.getUrl());
    if (hosts.size() <= 1) {
      return null;
    }
    List<String> order = new ArrayList<String>(hosts);
    // Prefer hosts that already have live tracked sessions.
    order.sort(new java.util.Comparator<String>() {
      @Override
      public int compare(String a, String b) {
        int oa = hostOpenCount(a);
        int ob = hostOpenCount(b);
        return Integer.compare(ob, oa);
      }
    });
    for (String host : order) {
      String url = JdbcPostgresqlUrls.singleHostUrl(endpoint.getUrl(), host);
      if (url == null) {
        continue;
      }
      JdbcConnectionInfo single = new JdbcConnectionInfo(
          endpoint.getName(),
          endpoint.getDriverClass(),
          url,
          endpoint.getUser(),
          endpoint.getPassword(),
          endpoint.getRole(),
          endpoint.getFailover());
      try {
        Connection conn = openSingle(single);
        trackOpen(conn, index);
        log.info("JDBC multi-host fallback connected via {}", host);
        return new Opened(conn, index);
      } catch (Exception e) {
        log.warn("JDBC single-host fallback failed {}: {}", host, e.getMessage());
      }
    }
    return null;
  }

  private int hostOpenCount(String host) {
    if (host == null) {
      return 0;
    }
    AtomicInteger c = openByHost.get(host);
    if (c != null) {
      return c.get();
    }
    // Also match by IP prefix when map keys are host:port.
    int best = 0;
    for (Map.Entry<String, AtomicInteger> e : openByHost.entrySet()) {
      if (e.getKey() != null
          && (e.getKey().equals(host) || e.getKey().startsWith(host + ":") || host.startsWith(e.getKey()))) {
        best = Math.max(best, e.getValue().get());
      }
    }
    return best;
  }

  private static String label(JdbcConnectionInfo info) {
    return info.getName() != null && !info.getName().isEmpty() ? info.getName() : info.getUrl();
  }
}
