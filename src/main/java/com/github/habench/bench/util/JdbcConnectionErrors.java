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

import java.sql.SQLException;

/** Detects JDBC errors that warrant reconnecting on another endpoint. */
public final class JdbcConnectionErrors {
  private JdbcConnectionErrors() {}

  public static boolean isConnectionError(Throwable error) {
    Throwable current = error;
    while (current != null) {
      if (current instanceof SQLException) {
        if (isSqlConnectionError((SQLException) current)) {
          return true;
        }
      }
      if (isMessageConnectionError(current.getMessage())) {
        return true;
      }
      current = current.getCause();
    }
    return false;
  }

  /**
   * SERIALIZABLE / deadlock conflicts (KaiwuDB, CockroachDB, PostgreSQL) that should be
   * retried on the same connection — not treated as endpoint failure.
   */
  public static boolean isRetryableSql(Throwable t) {
    Throwable cur = t;
    while (cur != null) {
      if (cur instanceof SQLException) {
        SQLException sql = (SQLException) cur;
        String state = sql.getSQLState();
        if ("40001".equals(state) || "40P01".equals(state)) {
          return true;
        }
        String msg = sql.getMessage();
        if (msg != null) {
          String m = msg.toLowerCase();
          if (m.contains("restart transaction")
              || m.contains("transactionretry")
              || m.contains("retry_async_write")
              || m.contains("retry txn")
              || m.contains("writetooold")
              || m.contains("write too old")
              || m.contains("serialization failure")
              || m.contains("deadline expired")
              || m.contains("gettableschema")
              // CRDB/PG: after RETRY_ASYNC_WRITE_FAILURE rollback, old PreparedStatement is dead;
              // LoadDataWorker recreates stmts and retries the job.
              || m.contains("statement has been closed")
              || m.contains("statement is closed")
              || m.contains("this statement has been closed")
              || m.contains("statement 已经被关闭")
              || m.contains("已经被关闭")) {
            return true;
          }
        }
      }
      cur = cur.getCause();
    }
    return false;
  }

  private static boolean isSqlConnectionError(SQLException sql) {
    String state = sql.getSQLState();
    if (state != null) {
      if (state.startsWith("08")) {
        return true;
      }
      if ("57P01".equals(state) || "57P02".equals(state) || "57P03".equals(state)) {
        return true;
      }
    }
    int vendor = sql.getErrorCode();
    // MySQL / MariaDB / TiDB common disconnect codes
    if (vendor == 2006 || vendor == 2013 || vendor == 2014 || vendor == 2055) {
      return true;
    }
    // TDengine RS/WebSocket often surfaces only the low 16 bits (e.g. 0x529 / 0xb).
    if (vendor == 0x529 || vendor == 0x530 || vendor == 0x903 || vendor == 0x901
        || vendor == 0x106 || vendor == 0xb) {
      return true;
    }
    return isMessageConnectionError(sql.getMessage());
  }

  private static boolean isMessageConnectionError(String message) {
    if (message == null || message.isEmpty()) {
      return false;
    }
    String lower = message.toLowerCase();
    if (lower.contains("connection refused")
        || lower.contains("connection reset")
        || lower.contains("connection closed")
        || lower.contains("connection has been closed")
        || lower.contains("broken pipe")
        || lower.contains("server closed the connection")
        || lower.contains("terminating connection")
        || lower.contains("no route to host")
        || lower.contains("communications link failure")
        || lower.contains("connection is not available")
        || lower.contains("connection timed out")
        || lower.contains("connect timed out")
        || lower.contains("i/o error")
        || lower.contains("io exception")
        || lower.contains("eofexception")
        || lower.contains("socket closed")
        || lower.contains("sockettimeout")
        || lower.contains("lost connection")
        || lower.contains("gone away")
        || lower.contains("node unavailable")
        || lower.contains("not accepting clients")
        || lower.contains("not currently accepting")
        || lower.contains("server is not ready")
        || lower.contains("unable to write")
        || lower.contains("broken connection")
        || lower.contains("this connection has been closed")
        || lower.contains("an i/o error occurred")
        || lower.contains("unexpected eof")
        || lower.contains("network is unreachable")
        // IoTDB JDBC after DataNode kill — must rotate endpoint, not kill writers.
        || lower.contains("fail to reconnect")
        || lower.contains("failed to reconnect")
        || lower.contains("cannot reconnect")
        || lower.contains("no available node")
        || lower.contains("no dens available")
        || lower.contains("session is closed")
        || lower.contains("ttransport")
        || lower.contains("broken transport")
        || lower.contains("no connection")
        || lower.contains("reconnect in progress")
        // TDengine after dnode/taosd kill — vnode/leader transient; rotate + retry.
        || lower.contains("vnode stopped")
        || lower.contains("vnode is stopped")
        || lower.contains("vnode is closed")
        || lower.contains("vnode write is disabled")
        || lower.contains("sync leader is unreachable")
        || lower.contains("sync timeout")
        || lower.contains("sync write stall")
        || lower.contains("some vnode(s) out of service")
        || lower.contains("vnode(s) out of service")
        || lower.contains("0x529")
        || lower.contains("0x80000529")
        || lower.contains("0x903")
        || lower.contains("0x80000903")
        || lower.contains("0x106")
        || lower.contains("0x80000106")
        || lower.contains("0xb)")
        || lower.contains("(0xb)")
        || lower.contains("unable to establish connection")
        || lower.contains("read timed out")
        || lower.contains("socket timeout")) {
      return true;
    }
    return lower.contains("connection") && lower.contains("closed");
  }
}
