package com.github.habench.bench.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class JdbcEndpointPoolMetricsProductTest {
  @Test
  public void kaiwuPortsOverridePostgresMetadata() {
    String url =
        "jdbc:postgresql://10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269/defaultdb"
            + "?sslmode=disable&loadBalanceHosts=true";
    assertEquals("kaiwudb", JdbcEndpointPoolMetrics.productFromUrl(url));
    assertEquals("kaiwudb", JdbcEndpointPoolMetrics.normalizeProduct("PostgreSQL", url));
    assertTrue(JdbcEndpointPoolMetrics.looksLikeKaiwu(url.toLowerCase()));
    assertFalse(JdbcEndpointPoolMetrics.looksLikeCockroach(url.toLowerCase()));
  }

  @Test
  public void cockroachLabPortsNotConfusedWithKaiwu() {
    String url =
        "jdbc:postgresql://10.110.105.75:26367,10.110.105.76:26368,10.110.105.77:26369/defaultdb"
            + "?sslmode=disable&loadBalanceHosts=true";
    assertEquals("cockroachdb", JdbcEndpointPoolMetrics.productFromUrl(url));
    assertEquals("cockroachdb", JdbcEndpointPoolMetrics.normalizeProduct("PostgreSQL", url));
    assertEquals("cockroachdb", JdbcEndpointPoolMetrics.normalizeProduct("CockroachDB", url));
    assertTrue(JdbcEndpointPoolMetrics.looksLikeCockroach(url.toLowerCase()));
    assertFalse(JdbcEndpointPoolMetrics.looksLikeKaiwu(url.toLowerCase()));
  }

  @Test
  public void cockroachDefaultPort26257() {
    String url = "jdbc:postgresql://127.0.0.1:26257/defaultdb?sslmode=disable";
    assertEquals("cockroachdb", JdbcEndpointPoolMetrics.productFromUrl(url));
  }

  @Test
  public void plainPostgresUnchanged() {
    String url = "jdbc:postgresql://127.0.0.1:5432/postgres?sslmode=disable";
    assertEquals("postgresql", JdbcEndpointPoolMetrics.productFromUrl(url));
    assertEquals("postgresql", JdbcEndpointPoolMetrics.normalizeProduct("PostgreSQL", url));
  }

  @Test
  public void tidbPortOverridesMysqlMetadata() {
    String url =
        "jdbc:mysql://10.110.105.75:4000/test?useSSL=false&allowPublicKeyRetrieval=true";
    assertEquals("tidb", JdbcEndpointPoolMetrics.productFromUrl(url));
    assertEquals("tidb", JdbcEndpointPoolMetrics.normalizeProduct("MySQL", url));
  }

  @Test
  public void oceanbasePortOverridesMysqlMetadata() {
    String url =
        "jdbc:mysql://10.110.105.75:2881/test?useSSL=false&allowPublicKeyRetrieval=true";
    assertEquals("oceanbase", JdbcEndpointPoolMetrics.productFromUrl(url));
    assertEquals("oceanbase", JdbcEndpointPoolMetrics.normalizeProduct("MySQL", url));
  }

  @Test
  public void plainMysqlUnchanged() {
    String url =
        "jdbc:mysql://10.110.105.75:3306/test?useSSL=false&allowPublicKeyRetrieval=true";
    assertEquals("mysql", JdbcEndpointPoolMetrics.productFromUrl(url));
    assertEquals("mysql", JdbcEndpointPoolMetrics.normalizeProduct("MySQL", url));
  }

  @Test
  public void sanitizeRejectsWireCompatLieForCockroach() {
    assertEquals("", JdbcEndpointPoolMetrics.sanitizeDbVersion("cockroachdb", "PostgreSQL", "13.0.0"));
    assertEquals(
        "v25.4.3",
        JdbcEndpointPoolMetrics.sanitizeDbVersion(
            "cockroachdb",
            "CockroachDB",
            "CockroachDB CCL v25.4.3 (x86_64-pc-linux-gnu, built 2026/01/07)"));
  }

  @Test
  public void sanitizeRejectsWireCompatLieForKaiwu() {
    assertEquals("", JdbcEndpointPoolMetrics.sanitizeDbVersion("kaiwudb", "PostgreSQL", "13.0.0"));
    assertEquals(
        "KaiwuDB V3.2.1",
        JdbcEndpointPoolMetrics.sanitizeDbVersion("kaiwudb", "KaiwuDB", "KaiwuDB V3.2.1"));
  }

  @Test
  public void sanitizeShortensYugabyteBanner() {
    String banner =
        "PostgreSQL 15.12-YB-2026.1.0.0-b0 on x86_64-pc-linux-gnu, compiled by clang version 21.1.1";
    assertEquals(
        "YB-2026.1.0.0-b0",
        JdbcEndpointPoolMetrics.sanitizeDbVersion("yugabyte", "PostgreSQL", banner));
  }

  @Test
  public void sanitizeKeepsMysqlPostgres() {
    assertEquals("8.0.41", JdbcEndpointPoolMetrics.sanitizeDbVersion("mysql", "MySQL", "8.0.41"));
    assertEquals("16.4", JdbcEndpointPoolMetrics.sanitizeDbVersion("postgresql", "PostgreSQL", "16.4"));
  }
}
