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

package com.github.habench.bench.tpcc;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.bench.tpcc.loader.LoadData;
import com.github.habench.bench.util.JdbcDdlSessionTimeouts;
import com.github.habench.bench.util.JdbcSocketTimeouts;
import com.github.habench.bench.util.PropertiesFileResolver;

/**
 * Builds TPC-C schema + warehouse data for orchestrated runs
 * ({@code driver.prepareSchema: true}) and smoke ITs.
 */
public final class TpccSchemaBootstrap {
  private static final Logger log = LogManager.getLogger(TpccSchemaBootstrap.class);

  private TpccSchemaBootstrap() {}

  /**
   * If {@code bmsql_warehouse} is missing, empty, or load looks incomplete (many customers
   * without orders), create schema, load data, and add indexes.
   * Uses the resolved properties file ({@code conn}/{@code user}/{@code password}/…).
   */
  public static void prepareIfNeeded(String propertiesFile) throws Exception {
    prepareIfNeeded(propertiesFile, false);
  }

  /**
   * @param forceRecreate when true, always drop TPC-C tables and reload (even if data looks complete)
   */
  public static void prepareIfNeeded(String propertiesFile, boolean forceRecreate) throws Exception {
    String propPath = PropertiesFileResolver.resolve(propertiesFile);
    Properties ini = new Properties();
    try (InputStream in = Files.newInputStream(Path.of(propPath))) {
      ini.load(in);
    }
    String url = ini.getProperty("conn");
    String user = ini.getProperty("user", "");
    String password = ini.getProperty("password", "");
    String driver = ini.getProperty("driver", "org.postgresql.Driver");
    int wantWh = parsePositiveInt(ini.getProperty("warehouses"), 0);
    Class.forName(driver);

    LoadHealth health = inspectLoad(url, user, password);
    if (forceRecreate) {
      log.warn("TPC-C recreateSchema=true: dropping tables and reloading (warehouses={}, orders={})",
          Long.valueOf(health.warehouses), Long.valueOf(health.orders));
      if (health.warehouses > 0 || tableLikelyExists(url, user, password)) {
        dropSchema(url, user, password);
      }
    } else if (health.complete && (wantWh <= 0 || health.warehouses >= wantWh)) {
      log.info("TPC-C schema already present (warehouses={}, orders={}, customersWithoutOrders={}); "
          + "skip data load, ensure indexes",
          Long.valueOf(health.warehouses), Long.valueOf(health.orders),
          Long.valueOf(health.customersWithoutOrders));
      // Prior runs may have timed out mid-indexCreates; repair missing PKs/indexes without reload.
      ensureIndexes(url, user, password);
      return;
    } else if (health.warehouses > 0) {
      log.warn("TPC-C data incomplete (warehouses={}, orders={}, customersWithoutOrders={}); "
          + "dropping tables and reloading for warehouses={}",
          Long.valueOf(health.warehouses), Long.valueOf(health.orders),
          Long.valueOf(health.customersWithoutOrders), Integer.valueOf(wantWh));
      dropSchema(url, user, password);
    }
    log.info("TPC-C prepareSchema: creating tables + loading warehouses from {}", propPath);
    prepareSchemaAndData(propPath, url, user, password);
  }

  private static boolean tableLikelyExists(String url, String user, String password) {
    try (Connection conn = DriverManager.getConnection(url, nullToEmpty(user), nullToEmpty(password));
        Statement stmt = conn.createStatement();
        ResultSet rs = stmt.executeQuery("SELECT 1 FROM bmsql_warehouse WHERE 1=0")) {
      return true;
    } catch (Exception e) {
      return false;
    }
  }

  public static void prepareSchemaAndData(String propsAbsolutePath, String url, String user,
      String password) throws Exception {
    Properties ini = new Properties();
    try (InputStream in = Files.newInputStream(Path.of(propsAbsolutePath))) {
      ini.load(in);
    }
    String driver = ini.getProperty("driver", "org.postgresql.Driver");
    Class.forName(driver);
    String ddlUrl = JdbcSocketTimeouts.forDdl(url);
    if (!ddlUrl.equals(url)) {
      log.info("TPC-C DDL using raised socketTimeout (OLTP props must not abort indexCreates)");
    }
    try (Connection conn =
        DriverManager.getConnection(ddlUrl, nullToEmpty(user), nullToEmpty(password))) {
      conn.setAutoCommit(true);
      JdbcDdlSessionTimeouts.apply(conn, ddlUrl);
      runSqlResource(conn, "sql.common/tableCreates.sql");
      runSqlResource(conn, "sql.common/extraCommandsBeforeLoad.sql");
    }

    String previous = System.getProperty("prop");
    try {
      System.setProperty("prop", propsAbsolutePath);
      jTPCCRandom.resetGlobal();
      LoadData.main(new String[0]);
    } finally {
      if (previous != null) {
        System.setProperty("prop", previous);
      } else {
        System.clearProperty("prop");
      }
      jTPCCRandom.resetGlobal();
    }

    // Abort if parallel load left incomplete warehouses (e.g. OB tenant OOM).
    int wantWh = parsePositiveInt(ini.getProperty("warehouses"), 0);
    LoadHealth after = inspectLoad(url, user, password);
    if (wantWh > 0 && (after.warehouses < wantWh || !after.complete)) {
      throw new IllegalStateException(String.format(
          "TPC-C LoadData incomplete after workers finished (want warehouses=%d, got warehouses=%d, "
              + "orders=%d, customersWithoutOrders=%d)",
          Integer.valueOf(wantWh), Long.valueOf(after.warehouses), Long.valueOf(after.orders),
          Long.valueOf(after.customersWithoutOrders)));
    }

    ensureIndexes(url, user, password);
  }

  /**
   * Run {@code indexCreates.sql} with a DDL-oriented JDBC URL ({@code socketTimeout=0}) so large
   * warehouse PK builds are not aborted by short OLTP timeouts in props.
   */
  static void ensureIndexes(String url, String user, String password) throws Exception {
    String ddlUrl = JdbcSocketTimeouts.forDdl(url);
    try (Connection conn =
        DriverManager.getConnection(ddlUrl, nullToEmpty(user), nullToEmpty(password))) {
      conn.setAutoCommit(true);
      JdbcDdlSessionTimeouts.apply(conn, ddlUrl);
      try {
        runSqlResource(conn, "sql.common/indexCreates.sql");
      } catch (Exception e) {
        // Do not discard a finished multi-hour load only for mid-run JAR rewrite (ZipException).
        // Other failures (timeout, DDL error) leave tables without PK/indexes — fail hard.
        String msg = e.toString();
        if (msg.contains("ZipException") || msg.contains("zip file")) {
          log.warn("TPC-C indexCreates after load failed (data kept, jar rewrite): {}", msg);
        } else {
          throw e;
        }
      }
    }
  }

  public static Path writeMinimalProps(Path runDir, String fileName, String url, String user,
      String password) throws IOException {
    Path props = runDir.resolve(fileName);
    StringBuilder sb = new StringBuilder();
    sb.append("db=postgres\n");
    sb.append("driver=org.postgresql.Driver\n");
    sb.append("application=Generic\n");
    sb.append("conn=").append(url).append('\n');
    sb.append("user=").append(nullToEmpty(user)).append('\n');
    sb.append("password=").append(nullToEmpty(password)).append('\n');
    sb.append("uiEnabled=false\n");
    sb.append("warehouses=1\n");
    sb.append("useWarehouseFrom=-1\n");
    sb.append("useWarehouseTo=-1\n");
    sb.append("loadWorkers=2\n");
    sb.append("monkeys=1\n");
    sb.append("sutThreads=2\n");
    sb.append("maxDeliveryBGThreads=2\n");
    sb.append("maxDeliveryBGPerWarehouse=1\n");
    sb.append("rampupMins=0\n");
    sb.append("rampupSUTMins=0\n");
    sb.append("rampupTerminalMins=0\n");
    sb.append("runMins=1\n");
    sb.append("reportIntervalSecs=5\n");
    sb.append("restartSUTThreadProbability=0.0\n");
    sb.append("keyingTimeMultiplier=0.1\n");
    sb.append("thinkTimeMultiplier=0.1\n");
    sb.append("terminalMultiplier=1\n");
    sb.append("traceTerminalIO=false\n");
    sb.append("paymentWeight=43.2\n");
    sb.append("orderStatusWeight=4.2\n");
    sb.append("deliveryWeight=4.2\n");
    sb.append("stockLevelWeight=4.2\n");
    sb.append("rollbackPercent=1.01\n");
    Files.writeString(props, sb.toString(), StandardCharsets.UTF_8);
    return props;
  }

  private static final class LoadHealth {
    final long warehouses;
    final long orders;
    final long customersWithoutOrders;
    final boolean complete;

    LoadHealth(long warehouses, long orders, long customersWithoutOrders, boolean complete) {
      this.warehouses = warehouses;
      this.orders = orders;
      this.customersWithoutOrders = customersWithoutOrders;
      this.complete = complete;
    }
  }

  private static LoadHealth inspectLoad(String url, String user, String password) {
    // Use DDL-oriented timeouts: OB default ob_query_timeout (~10s) aborts the
    // customers-without-orders anti-join on wh100 even when load finished cleanly.
    String inspectUrl = JdbcSocketTimeouts.forDdl(url);
    try (Connection conn =
            DriverManager.getConnection(inspectUrl, nullToEmpty(user), nullToEmpty(password));
        Statement stmt = conn.createStatement()) {
      JdbcDdlSessionTimeouts.apply(conn, inspectUrl);
      long warehouses = scalarLong(stmt, "SELECT COUNT(*) FROM bmsql_warehouse");
      if (warehouses <= 0) {
        return new LoadHealth(0, 0, 0, false);
      }
      long orders = scalarLong(stmt, "SELECT COUNT(*) FROM bmsql_oorder");
      // Full load: ~3000 orders/district × 10 districts/WH. Allow 1% slack for
      // rare worker aborts on SERIALIZABLE (KaiwuDB/CRDB).
      long minOrders = warehouses * 10L * 3000L * 99L / 100L;
      long withoutOrders = 0;
      boolean probeOk = true;
      try {
        withoutOrders = scalarLong(stmt,
            "SELECT COUNT(*) FROM bmsql_customer c WHERE NOT EXISTS ("
                + "SELECT 1 FROM bmsql_oorder o "
                + "WHERE o.o_w_id = c.c_w_id AND o.o_d_id = c.c_d_id AND o.o_c_id = c.c_id)");
      } catch (Exception e) {
        probeOk = false;
        log.warn("TPC-C integrity probe (customers without orders) failed: {}", e.getMessage());
        // Warehouse + order counts already prove a full load; do not fail the whole
        // prepare on a heavy anti-join timeout (seen on OceanBase wh100).
        if (orders >= minOrders) {
          log.warn("TPC-C integrity probe skipped after timeout; treating load as complete "
              + "(warehouses={}, orders={})", Long.valueOf(warehouses), Long.valueOf(orders));
          withoutOrders = 0;
        } else {
          withoutOrders = Long.MAX_VALUE;
        }
      }
      long maxWithout = Math.max(100L, warehouses * 10L);
      boolean complete = orders >= minOrders && (probeOk ? withoutOrders <= maxWithout
          : withoutOrders != Long.MAX_VALUE);
      return new LoadHealth(warehouses, orders, withoutOrders, complete);
    } catch (Exception e) {
      return new LoadHealth(0, 0, 0, false);
    }
  }

  private static long scalarLong(Statement stmt, String sql) throws Exception {
    try (ResultSet rs = stmt.executeQuery(sql)) {
      if (!rs.next()) {
        return 0L;
      }
      return rs.getLong(1);
    }
  }

  private static void dropSchema(String url, String user, String password) throws Exception {
    String ddlUrl = JdbcSocketTimeouts.forDdl(url);
    try (Connection conn =
        DriverManager.getConnection(ddlUrl, nullToEmpty(user), nullToEmpty(password))) {
      conn.setAutoCommit(true);
      JdbcDdlSessionTimeouts.apply(conn, ddlUrl);
      String indexDrops = indexDropsResource(url);
      try {
        runSqlResource(conn, indexDrops);
      } catch (Exception e) {
        log.warn("TPC-C index drop (best-effort, {}): {}", indexDrops, e.getMessage());
      }
      runSqlResource(conn, "sql.common/tableDrops.sql");
    }
  }

  private static String indexDropsResource(String url) {
    if (url == null) {
      return "sql.common/indexDrops.sql";
    }
    String lower = url.toLowerCase();
    if (lower.startsWith("jdbc:mysql:")
        || lower.startsWith("jdbc:mariadb:")
        || lower.contains("jdbc:oceanbase:")) {
      return "sql.common/indexDrops.mysql.sql";
    }
    return "sql.common/indexDrops.sql";
  }

  private static int parsePositiveInt(String raw, int defaultValue) {
    if (raw == null || raw.trim().isEmpty()) {
      return defaultValue;
    }
    try {
      return Math.max(0, Integer.parseInt(raw.trim()));
    } catch (NumberFormatException e) {
      return defaultValue;
    }
  }

  private static boolean warehouseReady(String url, String user, String password) {
    LoadHealth health = inspectLoad(url, user, password);
    return health.complete;
  }

  private static void runSqlResource(Connection conn, String resource) throws Exception {
    String sqlText = readClasspathResource(resource);
    try (Statement stmt = conn.createStatement()) {
      for (String statement : splitSql(sqlText)) {
        if (statement.isEmpty()) {
          continue;
        }
        try {
          stmt.execute(statement);
        } catch (Exception e) {
          String msg = e.getMessage() != null ? e.getMessage().toLowerCase() : "";
          // Idempotent DDL: re-prepare / ensureIndexes after partial indexCreates.
          if (msg.contains("already exists")
              || msg.contains("duplicate")
              || msg.contains("multiple primary key")
              || msg.contains("doesn't exist")
              || msg.contains("does not exist")
              || msg.contains("check that column/key exists")
              || msg.contains("unknown key")
              || (msg.contains("constraint") && msg.contains("exist"))) {
            log.info("TPC-C SQL skip (already present): {}", statement.split("\n")[0]);
            continue;
          }
          throw e;
        }
      }
    }
  }

  private static String readClasspathResource(String resource) throws IOException {
    IOException last = null;
    InputStream in = null;
    try {
      in = Thread.currentThread().getContextClassLoader().getResourceAsStream(resource);
      if (in == null) {
        in = TpccSchemaBootstrap.class.getClassLoader().getResourceAsStream(resource);
      }
      if (in != null) {
        return readFully(in);
      }
    } catch (IOException | RuntimeException e) {
      last = e instanceof IOException ? (IOException) e : new IOException(e);
      if (in != null) {
        try {
          in.close();
        } catch (IOException ignored) {
          /* ignore */
        }
      }
    }
    // Fallback when the running JAR was rewritten mid-experiment (ZipException).
    for (Path cand : List.of(
        Path.of("src/main/resources").resolve(resource),
        Path.of("target/classes").resolve(resource),
        Path.of("../classes").resolve(resource))) {
      if (Files.isRegularFile(cand)) {
        log.warn("TPC-C reading SQL from filesystem fallback: {}", cand.toAbsolutePath());
        return Files.readString(cand, StandardCharsets.UTF_8);
      }
    }
    if (last != null) {
      throw last;
    }
    throw new IOException("classpath resource not found: " + resource);
  }

  private static String readFully(InputStream in) throws IOException {
    try (BufferedReader reader = new BufferedReader(
        new InputStreamReader(in, StandardCharsets.UTF_8))) {
      StringBuilder sb = new StringBuilder();
      String line;
      while ((line = reader.readLine()) != null) {
        sb.append(line).append('\n');
      }
      return sb.toString();
    }
  }

  static List<String> splitSql(String sqlText) {
    List<String> out = new ArrayList<String>();
    StringBuilder current = new StringBuilder();
    for (String rawLine : sqlText.split("\n")) {
      String line = rawLine.trim();
      if (line.isEmpty() || line.startsWith("--")) {
        continue;
      }
      current.append(line).append('\n');
      if (line.endsWith(";")) {
        String stmt = current.toString().trim();
        if (stmt.endsWith(";")) {
          stmt = stmt.substring(0, stmt.length() - 1).trim();
        }
        if (!stmt.isEmpty()) {
          out.add(stmt);
        }
        current.setLength(0);
      }
    }
    String tail = current.toString().trim();
    if (!tail.isEmpty()) {
      if (tail.endsWith(";")) {
        tail = tail.substring(0, tail.length() - 1).trim();
      }
      if (!tail.isEmpty()) {
        out.add(tail);
      }
    }
    return out;
  }

  private static String nullToEmpty(String value) {
    return value == null ? "" : value;
  }
}
