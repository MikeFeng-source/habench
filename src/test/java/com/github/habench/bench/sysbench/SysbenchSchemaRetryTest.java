package com.github.habench.bench.sysbench;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.sql.SQLException;

import org.junit.Test;

public class SysbenchSchemaRetryTest {
  @Test
  public void detectsKaiwuTransactionRetry() {
    SQLException e = new SQLException(
        "ERROR: restart transaction: TransactionRetryWithProtoRefreshError: "
            + "TransactionRetryError: retry txn (RETRY_ASYNC_WRITE_FAILURE - missing intent)",
        "40001");
    assertTrue(SysbenchSchema.isRetryableSql(e));
  }

  @Test
  public void ignoresOrdinaryErrors() {
    assertFalse(SysbenchSchema.isRetryableSql(new SQLException("syntax error", "42601")));
    assertFalse(SysbenchSchema.isRetryableSql(new IllegalStateException("nope")));
  }
}
