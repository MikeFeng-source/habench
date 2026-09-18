package com.github.habench.bench.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

public class JdbcPostgresqlUrlsTest {
  @Test
  public void mergeMultipleHosts() {
    JdbcConnectionInfo a = new JdbcConnectionInfo("n1", "org.postgresql.Driver",
        "jdbc:postgresql://10.0.0.1:26267/defaultdb?sslmode=disable", "root", "", "primary",
        "on-error");
    JdbcConnectionInfo b = new JdbcConnectionInfo("n2", "org.postgresql.Driver",
        "jdbc:postgresql://10.0.0.2:26268/defaultdb?sslmode=disable", "root", "", "replica",
        "on-error");
    JdbcConnectionInfo merged = JdbcPostgresqlUrls.mergeToMultiHost(Arrays.asList(a, b));
    assertTrue(JdbcPostgresqlUrls.isMultiHostUrl(merged.getUrl()));
    assertTrue(merged.getUrl().contains("10.0.0.1:26267"));
    assertTrue(merged.getUrl().contains("10.0.0.2:26268"));
    assertTrue(merged.getUrl().contains("loadBalanceHosts=true"));
    assertTrue(merged.getUrl().contains("connectTimeout=2"));
    assertEquals("cluster", merged.getName());
  }

  @Test
  public void enrichExistingMultiHost() {
    JdbcConnectionInfo one = new JdbcConnectionInfo(
        "org.postgresql.Driver",
        "jdbc:postgresql://a:1,b:2/db?sslmode=disable",
        "u",
        "p");
    JdbcConnectionInfo enriched =
        JdbcPostgresqlUrls.mergeToMultiHost(Collections.singletonList(one));
    assertTrue(enriched.getUrl().contains("loadBalanceHosts=true"));
    assertTrue(enriched.getUrl().contains("socketTimeout=30"));
  }

  @Test
  public void listHostsAndSingleHostUrl() {
    String url =
        "jdbc:postgresql://10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269/defaultdb?sslmode=disable";
    assertEquals(
        Arrays.asList("10.110.105.75:26267", "10.110.105.76:26268", "10.110.105.77:26269"),
        JdbcPostgresqlUrls.listHosts(url));
    String one = JdbcPostgresqlUrls.singleHostUrl(url, "10.110.105.76:26268");
    assertTrue(one.startsWith("jdbc:postgresql://10.110.105.76:26268/defaultdb"));
    assertTrue(one.contains("sslmode=disable"));
  }

}
