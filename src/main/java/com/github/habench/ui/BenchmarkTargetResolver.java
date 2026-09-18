/*
 * Copyright 2026 habench Contributors
 */
package com.github.habench.ui;

import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.github.habench.bench.util.JdbcClientDriverInfo;
import com.github.habench.bench.util.PropertiesFileResolver;
import com.github.habench.control.experiment.ConnectionEndpoint;
import com.github.habench.control.experiment.DriverConfig;
import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.control.experiment.TsbsConfig;
import com.github.habench.control.orchestrator.ExperimentRegistry;
import com.github.habench.control.orchestrator.ExperimentRun;

/** Resolves benchmark database and JDBC endpoints for the overview UI. */
public final class BenchmarkTargetResolver {
  private static final Pattern JDBC_DB_PATH =
      Pattern.compile("jdbc:[^:]+://[^/]+/([^?;]+)");
  private static final Pattern PASSWORD_QUERY =
      Pattern.compile("([?&]password=)[^&]*", Pattern.CASE_INSENSITIVE);

  private static final String[] PROPS_FALLBACK = {
      "props.postgresql.local",
      "props.cluster.local",
      "props.postgresql",
      "props.tdengine.local",
      "props.postgresql.local.example",
      "props.cluster.local.example",
  };

  private BenchmarkTargetResolver() {}

  public static Map<String, Object> resolveOverview() {
    Map<String, Object> out = new LinkedHashMap<String, Object>();
    ExperimentRun run = ExperimentRegistry.getLastRun();
    if (run != null && run.getConfig() != null) {
      fillFromExperiment(out, run.getConfig());
      enrichJdbcDriver(out, run.getConfig());
      return out;
    }
    fillFromProperties(out, null);
    enrichJdbcDriver(out, null);
    return out;
  }

  private static void fillFromExperiment(Map<String, Object> out, ExperimentConfig config) {
    DriverConfig driver = config.getDriver();
    if (driver != null && driver.getType() != null) {
      out.put("driver_type", driver.getType());
    }
    String database = resolveDatabase(config);
    if (database != null && !database.isEmpty()) {
      out.put("benchmark_database", database);
    }
    List<Map<String, String>> endpoints = resolveEndpoints(config);
    if (!endpoints.isEmpty()) {
      out.put("benchmark_endpoints", endpoints);
    }
  }

  /** Attach {@code jdbc_driver} like {@code postgresql-42.7.1}. */
  private static void enrichJdbcDriver(Map<String, Object> out, ExperimentConfig config) {
    String driverClass = null;
    String jdbcUrl = null;
    if (config != null) {
      if (config.getConnections() != null) {
        for (ConnectionEndpoint ep : config.getConnections()) {
          if (ep.getUrl() != null && !ep.getUrl().trim().isEmpty()) {
            jdbcUrl = ep.getUrl().trim();
            if (ep.getDriver() != null && !ep.getDriver().trim().isEmpty()) {
              driverClass = ep.getDriver().trim();
            }
            break;
          }
        }
      }
      DriverConfig driver = config.getDriver();
      if (driver != null) {
        if (driverClass == null) {
          driverClass = readPropsValue(driver.getPropertiesFile(), "driver");
        }
        if (jdbcUrl == null) {
          jdbcUrl = readPropsValue(driver.getPropertiesFile(), "conn");
        }
      }
    }
    if (driverClass == null && out.get("benchmark_endpoints") instanceof List) {
      @SuppressWarnings("unchecked")
      List<Map<String, String>> eps = (List<Map<String, String>>) out.get("benchmark_endpoints");
      if (!eps.isEmpty()) {
        jdbcUrl = eps.get(0).get("url");
      }
    }
    if (driverClass == null && jdbcUrl != null) {
      driverClass = defaultDriverClassForUrl(jdbcUrl);
    }
    // When only props fallback was used, also read driver from that props file name.
    if (driverClass == null && out.get("benchmark_endpoints") instanceof List) {
      @SuppressWarnings("unchecked")
      List<Map<String, String>> eps = (List<Map<String, String>>) out.get("benchmark_endpoints");
      if (!eps.isEmpty()) {
        String propsName = eps.get(0).get("name");
        if (propsName != null && propsName.startsWith("props.")) {
          driverClass = readPropsValue(propsName, "driver");
          if (jdbcUrl == null) {
            jdbcUrl = readPropsValue(propsName, "conn");
          }
        }
      }
    }
    String label = JdbcClientDriverInfo.resolveLabel(driverClass, jdbcUrl);
    if (label != null && !label.isEmpty()) {
      out.put("jdbc_driver", label);
    }
    if (driverClass != null && !driverClass.isEmpty()) {
      out.put("jdbc_driver_class", driverClass);
    }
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
    if (u.startsWith("jdbc:oracle:")) {
      return "oracle.jdbc.OracleDriver";
    }
    if (u.startsWith("jdbc:sqlserver:")) {
      return "com.microsoft.sqlserver.jdbc.SQLServerDriver";
    }
    return null;
  }

  private static String resolveDatabase(ExperimentConfig config) {
    DriverConfig driver = config.getDriver();
    if (driver == null) {
      return null;
    }
    String driverType = normalizeDriverType(driver.getType());

    if ("tsbs".equals(driverType)) {
      TsbsConfig tsbs = driver.getTsbs();
      if (tsbs != null) {
        String dbName = tsbs.getDbName();
        if (dbName != null && !dbName.trim().isEmpty()) {
          return dbName.trim();
        }
      }
    }

    String fromUrl = firstDatabaseFromConnections(config);
    if (fromUrl != null) {
      return fromUrl;
    }

    String conn = readPropsValue(driver.getPropertiesFile(), "conn");
    String fromConn = parseDatabaseFromUrl(conn);
    if (fromConn != null && !fromConn.isEmpty()) {
      return fromConn;
    }

    String fromProps = readPropsValue(driver.getPropertiesFile(), "db");
    if (fromProps != null && !fromProps.trim().isEmpty()) {
      return fromProps.trim();
    }

    return null;
  }

  private static String normalizeDriverType(String type) {
    return type == null ? "" : type.trim().toLowerCase();
  }

  private static String firstDatabaseFromConnections(ExperimentConfig config) {
    if (config.getConnections() == null) {
      return null;
    }
    for (ConnectionEndpoint ep : config.getConnections()) {
      String db = parseDatabaseFromUrl(ep.getUrl());
      if (db != null && !db.isEmpty()) {
        return db;
      }
    }
    return null;
  }

  private static List<Map<String, String>> resolveEndpoints(ExperimentConfig config) {
    List<Map<String, String>> list = new ArrayList<Map<String, String>>();
    if (config.getConnections() != null && !config.getConnections().isEmpty()) {
      for (ConnectionEndpoint ep : config.getConnections()) {
        if (ep.getUrl() == null || ep.getUrl().trim().isEmpty()) {
          continue;
        }
        Map<String, String> item = new LinkedHashMap<String, String>();
        item.put("name", ep.getName() != null ? ep.getName() : "");
        item.put("url", sanitizeUrl(ep.getUrl().trim()));
        list.add(item);
      }
      return list;
    }
    DriverConfig driver = config.getDriver();
    if (driver != null) {
      String conn = readPropsValue(driver.getPropertiesFile(), "conn");
      if (conn != null && !conn.isEmpty()) {
        Map<String, String> item = new LinkedHashMap<String, String>();
        item.put("name", driver.getPropertiesFile() != null ? driver.getPropertiesFile() : "jdbc");
        item.put("url", sanitizeUrl(conn));
        list.add(item);
      }
    }
    return list;
  }

  private static void fillFromProperties(Map<String, Object> out, String preferredFile) {
    if (preferredFile != null && !preferredFile.isEmpty()) {
      if (tryPropsFile(out, preferredFile)) {
        return;
      }
    }
    for (String name : PROPS_FALLBACK) {
      if (tryPropsFile(out, name)) {
        return;
      }
    }
  }

  private static boolean tryPropsFile(Map<String, Object> out, String propsFile) {
    try {
      Properties props = loadProps(propsFile);
      String db = props.getProperty("db");
      String conn = props.getProperty("conn");
      if ((db == null || db.trim().isEmpty()) && (conn == null || conn.trim().isEmpty())) {
        return false;
      }
      if (db != null && !db.trim().isEmpty()) {
        out.put("benchmark_database", db.trim());
      } else {
        String parsed = parseDatabaseFromUrl(conn);
        if (parsed != null && !parsed.isEmpty()) {
          out.put("benchmark_database", parsed);
        }
      }
      if (conn != null && !conn.trim().isEmpty()) {
        List<Map<String, String>> endpoints = new ArrayList<Map<String, String>>();
        Map<String, String> item = new LinkedHashMap<String, String>();
        item.put("name", propsFile);
        item.put("url", sanitizeUrl(conn.trim()));
        endpoints.add(item);
        out.put("benchmark_endpoints", endpoints);
      }
      return true;
    } catch (Exception ignored) {
      return false;
    }
  }

  private static Properties loadProps(String propsFile) throws Exception {
    String path = PropertiesFileResolver.resolve(propsFile);
    Properties props = new Properties();
    try (FileInputStream in = new FileInputStream(path)) {
      props.load(in);
    }
    return props;
  }

  private static String readPropsValue(String propsFile, String key) {
    if (propsFile == null || propsFile.trim().isEmpty()) {
      return null;
    }
    try {
      return loadProps(propsFile).getProperty(key);
    } catch (Exception e) {
      return null;
    }
  }

  static String parseDatabaseFromUrl(String jdbcUrl) {
    if (jdbcUrl == null || jdbcUrl.isEmpty()) {
      return null;
    }
    Matcher m = JDBC_DB_PATH.matcher(jdbcUrl);
    if (m.find()) {
      String db = m.group(1).trim();
      return db.isEmpty() ? null : db;
    }
    return null;
  }

  static String sanitizeUrl(String url) {
    if (url == null) {
      return "";
    }
    return PASSWORD_QUERY.matcher(url).replaceAll("$1***");
  }
}
