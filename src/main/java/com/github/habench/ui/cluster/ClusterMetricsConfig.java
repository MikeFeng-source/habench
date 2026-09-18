/*
 * Copyright 2026 habench Contributors
 */
package com.github.habench.ui.cluster;

import java.io.File;
import java.io.FileInputStream;
import java.util.Properties;

public final class ClusterMetricsConfig {
  private static volatile String httpBase = "http://127.0.0.1:8091";

  private ClusterMetricsConfig() {}

  public static String getHttpBase() {
    return httpBase;
  }

  public static void reload() {
    String runDir = System.getProperty("habench.run.dir");
    if (runDir == null || runDir.isEmpty()) {
      return;
    }
    String[] names = {
        "props.cluster.local",
        "props.postgresql.local",
        "props.postgresql",
        "props.cluster.local.example",
        "props.postgresql.local.example",
    };
    for (String name : names) {
      File file = new File(runDir, name);
      if (!file.isFile()) {
        continue;
      }
      try (FileInputStream in = new FileInputStream(file)) {
        Properties props = new Properties();
        props.load(in);
        String base = props.getProperty("clusterHttp");
        if (base == null || base.trim().isEmpty()) {
          base = props.getProperty("cluster_http");
        }
        if (base != null && !base.trim().isEmpty()) {
          httpBase = base.trim().replaceAll("/+$", "");
          return;
        }
        String httpAddr = props.getProperty("clusterHttpAddr");
        if (httpAddr != null && !httpAddr.trim().isEmpty()) {
          httpBase = "http://" + httpAddr.trim().replaceAll("/+$", "");
          return;
        }
      } catch (Exception ignored) {
        /* keep previous */
      }
    }
  }
}
