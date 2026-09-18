package com.github.habench.bench.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.github.habench.metric.TimeSeriesStore;

/**
 * Publishes per-endpoint open JDBC connection counts (client-side “pool” occupancy
 * for sticky worker connections managed by {@link JdbcEndpointManager}).
 */
public final class JdbcEndpointPoolMetrics {
  private static volatile String cachedDbProduct;
  private static volatile String cachedDbVersion;

  private JdbcEndpointPoolMetrics() {}

  public static void bind(JdbcEndpointManager manager) {
    cachedDbProduct = null;
    cachedDbVersion = null;
    if (manager != null) {
      manager.bindTracking();
    } else {
      JdbcEndpointManager.clearTracking();
    }
  }

  public static void clear() {
    cachedDbProduct = null;
    cachedDbVersion = null;
    JdbcEndpointManager.clearTracking();
  }

  public static void flushToStore(TimeSeriesStore store, long timestampNanos) {
    JdbcEndpointManager mgr = JdbcEndpointManager.trackingManager();
    if (mgr == null || store == null) {
      return;
    }
    // HA kill leaves sticky handles that are no longer usable — do not count them.
    mgr.reapUnusableConnections();
    int[] opens = mgr.openConnectionCounts();
    List<JdbcConnectionInfo> endpoints = mgr.getEndpoints();
    int total = 0;
    for (int i = 0; i < opens.length && i < endpoints.size(); i++) {
      total += opens[i];
      store.record("driver.jdbc.connections.open." + i, timestampNanos, opens[i]);
      store.record("driver.jdbc.endpoint." + i + ".blacklisted", timestampNanos,
          mgr.isBlacklisted(i) ? 1.0 : 0.0);
    }
    store.record("driver.jdbc.connections.open.total", timestampNanos, total);
  }

  /** Enrich a driver snapshot map with {@code jdbc_endpoints} array. */
  public static void enrichSnapshot(Map<String, Object> snap) {
    if (snap == null) {
      return;
    }
    JdbcEndpointManager mgr = JdbcEndpointManager.trackingManager();
    if (mgr == null) {
      snap.put("jdbc_endpoints", new ArrayList<Map<String, Object>>());
      snap.put("jdbc_connections_open_total", 0);
      return;
    }
    // Drop closed / backend-dead sticky sessions from Open Total (common after HA kill).
    mgr.reapUnusableConnections();
    List<JdbcConnectionInfo> endpoints = mgr.getEndpoints();
    List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
    int total = 0;

    if (mgr.isDriverMultiHost() && !endpoints.isEmpty()) {
      JdbcConnectionInfo cluster = endpoints.get(0);
      List<String> hosts = JdbcPostgresqlUrls.listHosts(cluster.getUrl());
      Map<String, Integer> byHost = mgr.openConnectionCountsByHost();
      java.util.LinkedHashSet<String> remaining =
          new java.util.LinkedHashSet<String>(byHost.keySet());
      int index = 0;
      for (String host : hosts) {
        int open = takeHostOpen(byHost, remaining, host);
        total += open;
        rows.add(endpointRow(index++, host, JdbcPostgresqlUrls.singleHostUrl(cluster.getUrl(), host),
            open, false));
      }
      for (String host : remaining) {
        int open = byHost.get(host) != null ? byHost.get(host).intValue() : 0;
        total += open;
        // KaiwuDB inet_server_addr historically produced "::/0" — never show as a node.
        if (open <= 0 || isBogusHostLabel(host)) {
          continue;
        }
        rows.add(endpointRow(index++, host, null, open, false));
      }
      if (rows.isEmpty()) {
        int[] opens = mgr.openConnectionCounts();
        int open = opens.length > 0 ? opens[0] : 0;
        total = open;
        rows.add(endpointRow(0,
            cluster.getName() != null && !cluster.getName().isEmpty() ? cluster.getName() : "cluster",
            cluster.getUrl(), open, mgr.isBlacklisted(0)));
      }
    } else {
      int[] opens = mgr.openConnectionCounts();
      for (int i = 0; i < endpoints.size(); i++) {
        JdbcConnectionInfo ep = endpoints.get(i);
        int open = i < opens.length ? opens[i] : 0;
        total += open;
        String name = ep.getName() != null && !ep.getName().isEmpty() ? ep.getName() : ("ep-" + i);
        rows.add(endpointRow(i, name, ep.getUrl(), open, mgr.isBlacklisted(i)));
      }
    }

    snap.put("jdbc_endpoints", rows);
    snap.put("jdbc_connections_open_total", total);
    JdbcConnectionInfo first = endpoints.isEmpty() ? null : endpoints.get(0);
    enrichJdbcDriverLabel(snap, first);
    enrichDbServerInfo(snap, first);
  }

  private static Map<String, Object> endpointRow(
      int index, String name, String url, int open, boolean blacklisted) {
    LinkedHashMap<String, Object> row = new LinkedHashMap<String, Object>();
    row.put("index", Integer.valueOf(index));
    row.put("name", name);
    if (url != null) {
      row.put("url", url);
    }
    row.put("open", Integer.valueOf(open));
    row.put("blacklisted", Boolean.valueOf(blacklisted));
    return row;
  }

  private static boolean isBogusHostLabel(String host) {
    if (host == null) {
      return true;
    }
    String h = host.trim().toLowerCase();
    return h.isEmpty() || "::/0".equals(h) || "::".equals(h) || "0.0.0.0".equals(h)
        || h.startsWith("::/0");
  }

  /** Prefer exact host:port match; also accept bare IP when only one candidate shares the IP. */
  private static int takeHostOpen(
      Map<String, Integer> byHost, java.util.Set<String> remaining, String configuredHost) {
    if (byHost == null || configuredHost == null) {
      return 0;
    }
    Integer exact = byHost.get(configuredHost);
    if (exact != null) {
      remaining.remove(configuredHost);
      return exact.intValue();
    }
    String hostOnly = configuredHost;
    int colon = configuredHost.lastIndexOf(':');
    if (colon > 0) {
      hostOnly = configuredHost.substring(0, colon);
    }
    String matchedKey = null;
    int matched = 0;
    for (String key : remaining) {
      if (key.equalsIgnoreCase(configuredHost) || key.equalsIgnoreCase(hostOnly)
          || key.startsWith(hostOnly + ":")) {
        matchedKey = key;
        matched = byHost.get(key) != null ? byHost.get(key).intValue() : 0;
        break;
      }
    }
    if (matchedKey != null) {
      remaining.remove(matchedKey);
      return matched;
    }
    return 0;
  }

  /**
   * Attach {@code jdbc_driver} / {@code jdbc_driver_class} for the overview rail
   * (e.g. {@code mysql-connector-java-8.0.23}).
   */
  public static void enrichJdbcDriverLabel(Map<String, Object> snap) {
    if (snap == null) {
      return;
    }
    if (snap.get("jdbc_driver") != null && !String.valueOf(snap.get("jdbc_driver")).isEmpty()) {
      return;
    }
    String url = firstUrlFromSnap(snap);
    if (url == null || url.isEmpty()) {
      return;
    }
    String driverClass = defaultDriverClassForUrl(url);
    String label = JdbcClientDriverInfo.resolveLabel(driverClass, url);
    if (label != null && !label.isEmpty()) {
      snap.put("jdbc_driver", label);
    }
    if (driverClass != null && !driverClass.isEmpty()) {
      snap.put("jdbc_driver_class", driverClass);
    }
  }

  /** Fill {@code db_product} / {@code db_version} from URL when ingest omitted them. */
  public static void enrichDbProductFromUrl(Map<String, Object> snap) {
    if (snap == null) {
      return;
    }
    if (snap.get("db_product") != null && !String.valueOf(snap.get("db_product")).trim().isEmpty()) {
      return;
    }
    String url = firstUrlFromSnap(snap);
    if (url == null || url.isEmpty()) {
      return;
    }
    String product = productFromUrl(url);
    if (product != null) {
      snap.put("db_product", product);
    }
  }

  private static void enrichJdbcDriverLabel(Map<String, Object> snap, JdbcConnectionInfo first) {
    if (snap == null || first == null) {
      return;
    }
    String driverClass = first.getDriverClass();
    if (driverClass == null || driverClass.trim().isEmpty()) {
      driverClass = defaultDriverClassForUrl(first.getUrl());
    }
    String label = JdbcClientDriverInfo.resolveLabel(driverClass, first.getUrl());
    if (label != null && !label.isEmpty()) {
      snap.put("jdbc_driver", label);
    }
    if (driverClass != null && !driverClass.isEmpty()) {
      snap.put("jdbc_driver_class", driverClass);
    }
  }

  private static void enrichDbServerInfo(Map<String, Object> snap, JdbcConnectionInfo first) {
    if (snap == null) {
      return;
    }
    if (cachedDbProduct != null && !cachedDbProduct.isEmpty()) {
      snap.put("db_product", cachedDbProduct);
      if (cachedDbVersion != null && !cachedDbVersion.isEmpty()) {
        snap.put("db_version", cachedDbVersion);
      }
      return;
    }
    if (first == null || first.getUrl() == null || first.getUrl().trim().isEmpty()) {
      return;
    }
    String productGuess = productFromUrl(first.getUrl());
    if (productGuess != null) {
      snap.put("db_product", productGuess);
    }
    Connection conn = null;
    try {
      String driverClass = first.getDriverClass();
      if (driverClass == null || driverClass.trim().isEmpty()) {
        driverClass = defaultDriverClassForUrl(first.getUrl());
      }
      if (driverClass != null && !driverClass.isEmpty()) {
        Class.forName(driverClass);
      }
      conn = DriverManager.getConnection(first.getUrl(), first.getUser(), first.getPassword());
      java.sql.DatabaseMetaData md = conn.getMetaData();
      if (md != null) {
        String metaName = md.getDatabaseProductName();
        String product = normalizeProduct(metaName, first.getUrl());
        String version = md.getDatabaseProductVersion();
        String sqlVersion = probeSqlVersion(conn, product);
        if (sqlVersion != null && !sqlVersion.isEmpty()) {
          version = sqlVersion;
        }
        version = sanitizeDbVersion(product, metaName, version);
        if (product != null && !product.isEmpty()) {
          cachedDbProduct = product;
          snap.put("db_product", product);
        }
        if (version != null && !version.isEmpty()) {
          cachedDbVersion = version;
          snap.put("db_version", version);
        }
        String label = JdbcClientDriverInfo.resolveLabel(conn, driverClass, first.getUrl());
        if (label != null && !label.isEmpty()) {
          snap.put("jdbc_driver", label);
        }
      }
    } catch (Exception ignored) {
      /* best-effort; URL-derived product already set */
      if (productGuess != null && snap.get("db_version") == null) {
        snap.put("db_version", "");
        cachedDbVersion = "";
        if (cachedDbProduct == null) {
          cachedDbProduct = productGuess;
        }
      }
    } finally {
      JdbcEndpointManager.closeQuietly(conn);
    }
  }

  /**
   * Prefer {@code SELECT version()} / {@code @@version} when it identifies the peer;
   * wire {@link java.sql.DatabaseMetaData#getDatabaseProductVersion()} often lies
   * (e.g. CockroachDB → {@code 13.0.0}).
   */
  static String probeSqlVersion(Connection conn, String product) {
    if (conn == null) {
      return null;
    }
    String p = product != null ? product.toLowerCase(Locale.ROOT) : "";
    String sql;
    if ("mysql".equals(p) || "mariadb".equals(p) || "tidb".equals(p) || "oceanbase".equals(p)) {
      sql = "SELECT @@version";
    } else {
      sql = "SELECT version()";
    }
    try (java.sql.Statement st = conn.createStatement();
        java.sql.ResultSet rs = st.executeQuery(sql)) {
      if (rs.next()) {
        String v = rs.getString(1);
        return v != null ? v.trim() : null;
      }
    } catch (Exception ignored) {
      /* optional */
    }
    return null;
  }

  /** YugabyteDB YSQL default / lab port 5433; DB name or URL may contain yugabyte. */
  static boolean looksLikeYugabyte(String jdbcUrlLower) {
    if (jdbcUrlLower == null) {
      return false;
    }
    String u = jdbcUrlLower.toLowerCase(Locale.ROOT);
    if (u.contains("yugabyte")) {
      return true;
    }
    return u.matches("(?s).*:(5433)([/,?].*)?");
  }

  private static final Pattern YB_VER =
      Pattern.compile("(?i)YB-([0-9]+(?:\\.[0-9]+)*(?:-b[0-9]+)?)");
  private static final Pattern CRDB_VER =
      Pattern.compile("(?i)CockroachDB[^0-9]*v?([0-9]+\\.[0-9]+\\.[0-9]+)");
  private static final Pattern OB_VER =
      Pattern.compile("(?i)OceanBase[^\\s]*?(?:_CE)?[_-]?v?([0-9]+(?:\\.[0-9]+)*)");
  private static final Pattern TIDB_VER =
      Pattern.compile("(?i)TiDB[_-]?v?([0-9]+(?:\\.[0-9]+)*)");
  private static final int MAX_VERSION_DISPLAY_LEN = 48;

  /**
   * Drop wire-compatibility lies and shorten verbose {@code SELECT version()} banners.
   * Returns empty string when the product version cannot be recognized cleanly (UI hides it).
   */
  static String sanitizeDbVersion(String product, String jdbcProductName, String version) {
    if (version == null || version.trim().isEmpty()) {
      return "";
    }
    String v = version.trim();
    String low = v.toLowerCase(Locale.ROOT);
    String p = product != null ? product.toLowerCase(Locale.ROOT) : "";
    String meta = jdbcProductName != null ? jdbcProductName.toLowerCase(Locale.ROOT) : "";

    if ("cockroachdb".equals(p)) {
      if (!(low.contains("cockroach") || meta.contains("cockroach"))) {
        return "";
      }
      Matcher m = CRDB_VER.matcher(v);
      return m.find() ? "v" + m.group(1) : shortenOrEmpty(v);
    }
    if ("kaiwudb".equals(p)) {
      if (!(low.contains("kaiwu") || low.contains("kwbase") || meta.contains("kaiwu"))) {
        return "";
      }
      return shortenOrEmpty(v);
    }
    if ("yugabyte".equals(p)) {
      if (!(low.contains("yugabyte") || low.contains("-yb-") || meta.contains("yugabyte"))) {
        return "";
      }
      Matcher m = YB_VER.matcher(v);
      return m.find() ? "YB-" + m.group(1) : "";
    }
    if ("tidb".equals(p)) {
      if (!(low.contains("tidb") || meta.contains("tidb"))) {
        return "";
      }
      Matcher m = TIDB_VER.matcher(v);
      return m.find() ? "TiDB-v" + m.group(1) : shortenOrEmpty(v);
    }
    if ("oceanbase".equals(p)) {
      if (!(low.contains("oceanbase") || meta.contains("oceanbase"))) {
        return "";
      }
      Matcher m = OB_VER.matcher(v);
      if (m.find()) {
        return "OceanBase " + m.group(1);
      }
      return shortenOrEmpty(v);
    }
    if ("tdengine".equals(p)) {
      if (!(low.contains("tdengine") || low.contains("taos") || meta.contains("taos"))) {
        return "";
      }
      return shortenOrEmpty(v);
    }
    return shortenOrEmpty(v);
  }

  private static String shortenOrEmpty(String v) {
    if (v == null || v.isEmpty()) {
      return "";
    }
    String oneLine = v.replaceAll("\\s+", " ").trim();
    if (oneLine.length() <= MAX_VERSION_DISPLAY_LEN) {
      return oneLine;
    }
    // Too long and no product-specific parse — do not display.
    return "";
  }

  static String normalizeProduct(String productName, String jdbcUrl) {
    String fromUrl = productFromUrl(jdbcUrl);
    // Wire-compatible peers: DatabaseMetaData often reports the wire product
    // ("MySQL" / "PostgreSQL"). Prefer URL-derived peer name when definitive.
    if ("tidb".equals(fromUrl)
        || "oceanbase".equals(fromUrl)
        || "kaiwudb".equals(fromUrl)
        || "cockroachdb".equals(fromUrl)
        || "yugabyte".equals(fromUrl)) {
      return fromUrl;
    }
    if (productName != null && !productName.trim().isEmpty()) {
      String n = productName.trim().toLowerCase(Locale.ROOT);
      if (n.contains("mariadb")) {
        return "mariadb";
      }
      if (n.contains("mysql")) {
        return "mysql";
      }
      if (n.contains("cockroach")) {
        return "cockroachdb";
      }
      if (n.contains("kaiwu")) {
        return "kaiwudb";
      }
      if (n.contains("yugabyte") || n.contains("-yb-")) {
        return "yugabyte";
      }
      if (n.contains("postgres")) {
        return "postgresql";
      }
      if (n.contains("oceanbase")) {
        return "oceanbase";
      }
      if (n.contains("tidb")) {
        return "tidb";
      }
      if (n.contains("tdengine") || n.contains("taos")) {
        return "tdengine";
      }
    }
    return fromUrl;
  }

  static String productFromUrl(String jdbcUrl) {
    if (jdbcUrl == null) {
      return null;
    }
    String u = jdbcUrl.toLowerCase(Locale.ROOT);
    if (u.startsWith("jdbc:mariadb:")) {
      return "mariadb";
    }
    if (u.startsWith("jdbc:mysql:") || u.contains("jdbc:oceanbase:")) {
      if (u.contains(":2881") || u.contains("oceanbase")) {
        return "oceanbase";
      }
      if (u.contains(":4000") || u.contains("tidb")) {
        return "tidb";
      }
      return "mysql";
    }
    if (u.startsWith("jdbc:postgresql:")) {
      if (looksLikeCockroach(u)) {
        return "cockroachdb";
      }
      if (looksLikeKaiwu(u)) {
        return "kaiwudb";
      }
      if (looksLikeYugabyte(u)) {
        return "yugabyte";
      }
      return "postgresql";
    }
    if (u.startsWith("jdbc:taos") || u.startsWith("jdbc:taosws:")) {
      return "tdengine";
    }
    return null;
  }

  /**
   * CockroachDB: default SQL port 26257; this lab uses 26367–26369.
   * Explicit "cockroach" in URL also counts.
   */
  static boolean looksLikeCockroach(String jdbcUrlLower) {
    if (jdbcUrlLower == null) {
      return false;
    }
    String u = jdbcUrlLower.toLowerCase(Locale.ROOT);
    if (u.contains("cockroach")) {
      return true;
    }
    // :26257 (default) or lab :26367/:26368/:26369
    return u.matches("(?s).*:(26257|2636\\d)([/,?].*)?");
  }

  /** KaiwuDB lab SQL ports 26267–26269 (and nearby 2626x except CRDB 26257). */
  static boolean looksLikeKaiwu(String jdbcUrlLower) {
    if (jdbcUrlLower == null) {
      return false;
    }
    String u = jdbcUrlLower.toLowerCase(Locale.ROOT);
    if (u.contains("kaiwu")) {
      return true;
    }
    // :26267 / :26268 / :26269 — not :26257 (Cockroach default)
    return u.matches("(?s).*:(2626\\d)([/,?].*)?");
  }

  /** @deprecated use {@link #looksLikeKaiwu} / {@link #looksLikeCockroach} */
  static boolean looksLikeKaiwuOrCockroach(String jdbcUrlLower) {
    return looksLikeKaiwu(jdbcUrlLower) || looksLikeCockroach(jdbcUrlLower);
  }

  private static String firstUrlFromSnap(Map<String, Object> snap) {
    Object epsObj = snap.get("jdbc_endpoints");
    if (epsObj instanceof List) {
      @SuppressWarnings("unchecked")
      List<Map<String, Object>> eps = (List<Map<String, Object>>) epsObj;
      if (!eps.isEmpty() && eps.get(0) != null) {
        Object u = eps.get(0).get("url");
        if (u != null) {
          return String.valueOf(u);
        }
      }
    }
    return null;
  }

  private static String defaultDriverClassForUrl(String jdbcUrl) {
    if (jdbcUrl == null) {
      return null;
    }
    String u = jdbcUrl.toLowerCase();
    if (u.startsWith("jdbc:postgresql:")) {
      return "org.postgresql.Driver";
    }
    if (u.startsWith("jdbc:mysql:")) {
      return "com.mysql.cj.jdbc.Driver";
    }
    if (u.startsWith("jdbc:mariadb:")) {
      return "org.mariadb.jdbc.Driver";
    }
    if (u.startsWith("jdbc:taos") || u.startsWith("jdbc:taosws:")) {
      return "com.taosdata.jdbc.TSDBDriver";
    }
    return null;
  }
}
