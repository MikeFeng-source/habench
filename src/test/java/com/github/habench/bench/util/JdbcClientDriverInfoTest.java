/*
 * Copyright 2026 habench Contributors
 */
package com.github.habench.bench.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class JdbcClientDriverInfoTest {
  @Test
  public void resolvesPostgresqlArtifactAndVersion() {
    String label = JdbcClientDriverInfo.resolveLabel("org.postgresql.Driver",
        "jdbc:postgresql://127.0.0.1:5432/postgres");
    assertTrue("expected postgresql-* got " + label, label != null && label.startsWith("postgresql-"));
    assertTrue(label.contains("42."));
  }

  @Test
  public void mapsMysqlUrl() {
    String artifact = JdbcClientDriverInfo.artifactId(null, "jdbc:mysql://127.0.0.1:3306/test");
    assertEquals("mysql-connector-java", artifact);
  }

  @Test
  public void normalizeVersionTrimsBuildNoise() {
    assertEquals("42.7.1", JdbcClientDriverInfo.normalizeVersion("42.7.1 (build xyz)"));
  }
}
