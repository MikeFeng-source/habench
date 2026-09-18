package com.github.habench.bench.util;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Defers JDBC statement metrics until the result set is closed, recording rows fetched via {@link #next()}
 * and response bytes read via column getters.
 */
final class RowCountingResultSet implements InvocationHandler {
  private final ResultSet delegate;
  private final String sql;
  private final long startNanos;
  private int rowCount;
  private long bytesOut;
  private boolean recorded;

  private RowCountingResultSet(ResultSet delegate, String sql, long startNanos) {
    this.delegate = delegate;
    this.sql = sql;
    this.startNanos = startNanos;
  }

  static ResultSet wrap(ResultSet delegate, String sql, long startNanos) {
    return (ResultSet) Proxy.newProxyInstance(
        ResultSet.class.getClassLoader(),
        new Class<?>[] { ResultSet.class },
        new RowCountingResultSet(delegate, sql, startNanos));
  }

  @Override
  public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
    String name = method.getName();
    if ("next".equals(name) && method.getParameterCount() == 0) {
      boolean hasNext = (Boolean) method.invoke(delegate, args);
      if (hasNext) {
        rowCount++;
      }
      return hasNext;
    }
    if ("close".equals(name) && method.getParameterCount() == 0) {
      try {
        return method.invoke(delegate, args);
      } finally {
        finish();
      }
    }
    if (name.startsWith("get") && method.getParameterCount() <= 1 && !"getMetaData".equals(name)
        && !"getType".equals(name) && !"getConcurrency".equals(name)
        && !"getFetchDirection".equals(name) && !"getFetchSize".equals(name)
        && !"getHoldability".equals(name) && !"getStatement".equals(name)
        && !"getCursorName".equals(name) && !"getWarnings".equals(name)) {
      Object result = method.invoke(delegate, args);
      countResultBytes(name, result);
      return result;
    }
    try {
      return method.invoke(delegate, args);
    } catch (java.lang.reflect.InvocationTargetException e) {
      Throwable cause = e.getCause();
      if (cause instanceof SQLException) {
        throw cause;
      }
      if (cause instanceof RuntimeException) {
        throw cause;
      }
      if (cause instanceof Error) {
        throw cause;
      }
      throw cause != null ? cause : e;
    }
  }

  private void countResultBytes(String getterName, Object value) {
    if (value == null) {
      return;
    }
    if (value instanceof String) {
      bytesOut += ((String) value).getBytes(StandardCharsets.UTF_8).length;
      return;
    }
    if (value instanceof byte[]) {
      bytesOut += ((byte[]) value).length;
      return;
    }
    if (value instanceof BigDecimal) {
      bytesOut += ((BigDecimal) value).toPlainString().getBytes(StandardCharsets.UTF_8).length;
      return;
    }
    if (value instanceof Boolean) {
      bytesOut += 1;
      return;
    }
    if (value instanceof Number) {
      bytesOut += 8;
      return;
    }
    if ("getObject".equals(getterName) || "getRowId".equals(getterName)) {
      bytesOut += 8;
    }
  }

  private void finish() {
    if (recorded) {
      return;
    }
    recorded = true;
    JdbcStatementHelper.recordQueryComplete(sql, startNanos, rowCount, bytesOut);
  }
}
