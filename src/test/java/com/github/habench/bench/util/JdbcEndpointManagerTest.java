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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Array;
import java.sql.Blob;
import java.sql.CallableStatement;
import java.sql.Clob;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.NClob;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.SQLXML;
import java.sql.Savepoint;
import java.sql.Statement;
import java.sql.Struct;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.Test;

class JdbcEndpointManagerTest {

  @Test
  void markFailedHostMatchesUrlToken() {
    JdbcConnectionInfo a =
        new JdbcConnectionInfo("a", "com.mysql.cj.jdbc.Driver",
            "jdbc:mysql://10.0.0.1:4000/t", "root", "", "replica", "on-error");
    JdbcConnectionInfo b =
        new JdbcConnectionInfo("b", "com.mysql.cj.jdbc.Driver",
            "jdbc:mysql://10.0.0.2:4000/t", "root", "", "replica", "on-error");
    JdbcEndpointManager mgr =
        new JdbcEndpointManager(Arrays.asList(a, b), JdbcEndpointManager.Strategy.ROUND_ROBIN, 1, 0);
    mgr.markFailed(0, 60_000L);
    assertEquals(1, mgr.markFailedHost("10.0.0.2", 60_000L));
    assertTrue(mgr.markFailedHost("10.0.0.1", 60_000L) >= 1);
  }

  @Test
  void multiHostMarkFailedHostIsNoOp() {
    JdbcConnectionInfo multi = new JdbcConnectionInfo(
        "cluster",
        "org.postgresql.Driver",
        "jdbc:postgresql://10.0.0.1:26267,10.0.0.2:26268/db?sslmode=disable",
        "root",
        "",
        "primary",
        "on-error");
    JdbcEndpointManager mgr = new JdbcEndpointManager(
        Collections.singletonList(multi), JdbcEndpointManager.Strategy.MULTI_HOST, 1, 0);
    assertEquals(0, mgr.markFailedHost("10.0.0.2", 60_000L),
        "must not rewrite / denylist multi-host URLs from chaos host tokens");
  }

  @Test
  void abandonHostAccountingDropsOpenTotalForKilledHost() {
    JdbcConnectionInfo multi = new JdbcConnectionInfo(
        "cluster",
        "org.postgresql.Driver",
        "jdbc:postgresql://10.110.105.75:26267,10.110.105.76:26268/db?sslmode=disable",
        "root",
        "",
        "primary",
        "on-error");
    JdbcEndpointManager mgr = new JdbcEndpointManager(
        Collections.singletonList(multi), JdbcEndpointManager.Strategy.MULTI_HOST, 1, 0);

    Connection live = new StubConnection(false);
    Connection dead = new StubConnection(false);
    mgr.forceTrackForTest(live, 0, "10.110.105.76:26268");
    mgr.forceTrackForTest(dead, 0, "10.110.105.75:26267");

    assertEquals(2, mgr.openConnectionCounts()[0]);
    assertEquals(1, mgr.abandonHostAccounting("10.110.105.75"));
    assertEquals(1, mgr.openConnectionCounts()[0]);
    assertEquals(Integer.valueOf(1), mgr.openConnectionCountsByHost().get("10.110.105.76:26268"));
    Integer deadCount = mgr.openConnectionCountsByHost().get("10.110.105.75:26267");
    assertTrue(deadCount == null || deadCount.intValue() == 0);
  }

  @Test
  void reapUnusableDropsClosedConnections() {
    JdbcConnectionInfo ep = new JdbcConnectionInfo(
        "a", "org.postgresql.Driver", "jdbc:postgresql://127.0.0.1:5432/db", "u", "", "primary",
        "on-error");
    JdbcEndpointManager mgr =
        new JdbcEndpointManager(Collections.singletonList(ep), JdbcEndpointManager.Strategy.FAILOVER,
            1, 0);
    Connection closed = new StubConnection(true);
    Connection open = new StubConnection(false);
    mgr.forceTrackForTest(closed, 0, "127.0.0.1:5432");
    mgr.forceTrackForTest(open, 0, "127.0.0.1:5432");
    assertEquals(2, mgr.openConnectionCounts()[0]);
    assertEquals(1, mgr.reapUnusableConnections());
    assertEquals(1, mgr.openConnectionCounts()[0]);
  }

  /** Minimal Connection stub for open-count accounting tests. */
  private static final class StubConnection implements Connection {
    private final boolean closed;

    StubConnection(boolean closed) {
      this.closed = closed;
    }

    @Override
    public boolean isClosed() {
      return closed;
    }

    @Override
    public <T> T unwrap(Class<T> iface) throws SQLException {
      throw new SQLException("not a pg connection");
    }

    @Override
    public boolean isWrapperFor(Class<?> iface) {
      return false;
    }

    @Override public Statement createStatement() { throw new UnsupportedOperationException(); }
    @Override public PreparedStatement prepareStatement(String sql) { throw new UnsupportedOperationException(); }
    @Override public CallableStatement prepareCall(String sql) { throw new UnsupportedOperationException(); }
    @Override public String nativeSQL(String sql) { throw new UnsupportedOperationException(); }
    @Override public void setAutoCommit(boolean autoCommit) { throw new UnsupportedOperationException(); }
    @Override public boolean getAutoCommit() { throw new UnsupportedOperationException(); }
    @Override public void commit() { throw new UnsupportedOperationException(); }
    @Override public void rollback() { throw new UnsupportedOperationException(); }
    @Override public void close() { throw new UnsupportedOperationException(); }
    @Override public DatabaseMetaData getMetaData() { throw new UnsupportedOperationException(); }
    @Override public void setReadOnly(boolean readOnly) { throw new UnsupportedOperationException(); }
    @Override public boolean isReadOnly() { throw new UnsupportedOperationException(); }
    @Override public void setCatalog(String catalog) { throw new UnsupportedOperationException(); }
    @Override public String getCatalog() { throw new UnsupportedOperationException(); }
    @Override public void setTransactionIsolation(int level) { throw new UnsupportedOperationException(); }
    @Override public int getTransactionIsolation() { throw new UnsupportedOperationException(); }
    @Override public SQLWarning getWarnings() { throw new UnsupportedOperationException(); }
    @Override public void clearWarnings() { throw new UnsupportedOperationException(); }
    @Override public Statement createStatement(int resultSetType, int resultSetConcurrency) { throw new UnsupportedOperationException(); }
    @Override public PreparedStatement prepareStatement(String sql, int resultSetType, int resultSetConcurrency) { throw new UnsupportedOperationException(); }
    @Override public CallableStatement prepareCall(String sql, int resultSetType, int resultSetConcurrency) { throw new UnsupportedOperationException(); }
    @Override public Map<String, Class<?>> getTypeMap() { throw new UnsupportedOperationException(); }
    @Override public void setTypeMap(Map<String, Class<?>> map) { throw new UnsupportedOperationException(); }
    @Override public void setHoldability(int holdability) { throw new UnsupportedOperationException(); }
    @Override public int getHoldability() { throw new UnsupportedOperationException(); }
    @Override public Savepoint setSavepoint() { throw new UnsupportedOperationException(); }
    @Override public Savepoint setSavepoint(String name) { throw new UnsupportedOperationException(); }
    @Override public void rollback(Savepoint savepoint) { throw new UnsupportedOperationException(); }
    @Override public void releaseSavepoint(Savepoint savepoint) { throw new UnsupportedOperationException(); }
    @Override public Statement createStatement(int resultSetType, int resultSetConcurrency, int resultSetHoldability) { throw new UnsupportedOperationException(); }
    @Override public PreparedStatement prepareStatement(String sql, int resultSetType, int resultSetConcurrency, int resultSetHoldability) { throw new UnsupportedOperationException(); }
    @Override public CallableStatement prepareCall(String sql, int resultSetType, int resultSetConcurrency, int resultSetHoldability) { throw new UnsupportedOperationException(); }
    @Override public PreparedStatement prepareStatement(String sql, int autoGeneratedKeys) { throw new UnsupportedOperationException(); }
    @Override public PreparedStatement prepareStatement(String sql, int[] columnIndexes) { throw new UnsupportedOperationException(); }
    @Override public PreparedStatement prepareStatement(String sql, String[] columnNames) { throw new UnsupportedOperationException(); }
    @Override public Clob createClob() { throw new UnsupportedOperationException(); }
    @Override public Blob createBlob() { throw new UnsupportedOperationException(); }
    @Override public NClob createNClob() { throw new UnsupportedOperationException(); }
    @Override public SQLXML createSQLXML() { throw new UnsupportedOperationException(); }
    @Override public boolean isValid(int timeout) { return !closed; }
    @Override public void setClientInfo(String name, String value) { throw new UnsupportedOperationException(); }
    @Override public void setClientInfo(Properties properties) { throw new UnsupportedOperationException(); }
    @Override public String getClientInfo(String name) { throw new UnsupportedOperationException(); }
    @Override public Properties getClientInfo() { throw new UnsupportedOperationException(); }
    @Override public Array createArrayOf(String typeName, Object[] elements) { throw new UnsupportedOperationException(); }
    @Override public Struct createStruct(String typeName, Object[] attributes) { throw new UnsupportedOperationException(); }
    @Override public void setSchema(String schema) { throw new UnsupportedOperationException(); }
    @Override public String getSchema() { throw new UnsupportedOperationException(); }
    @Override public void abort(Executor executor) { throw new UnsupportedOperationException(); }
    @Override public void setNetworkTimeout(Executor executor, int milliseconds) { throw new UnsupportedOperationException(); }
    @Override public int getNetworkTimeout() { throw new UnsupportedOperationException(); }
  }
}
