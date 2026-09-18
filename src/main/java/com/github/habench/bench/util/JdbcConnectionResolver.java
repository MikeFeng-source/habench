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

import java.io.FileInputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import com.github.habench.control.experiment.ConnectionEndpoint;
import com.github.habench.control.experiment.ExperimentConfig;

public final class JdbcConnectionResolver {
  private JdbcConnectionResolver() {}

  public static JdbcEndpointManager resolveManager(ExperimentConfig config) throws Exception {
    List<JdbcConnectionInfo> endpoints = new ArrayList<JdbcConnectionInfo>();
    if (config.getConnections() != null && !config.getConnections().isEmpty()) {
      for (ConnectionEndpoint endpoint : config.getConnections()) {
        endpoints.add(JdbcConnectionInfo.fromEndpoint(endpoint));
      }
    } else {
      endpoints.add(resolveFromProperties(config));
    }
    JdbcEndpointManager.Strategy strategy =
        JdbcEndpointManager.Strategy.parse(config.getConnectionStrategy());
    if (strategy == JdbcEndpointManager.Strategy.MULTI_HOST
        || (endpoints.size() == 1 && JdbcPostgresqlUrls.isMultiHostUrl(endpoints.get(0).getUrl()))) {
      JdbcConnectionInfo merged = JdbcPostgresqlUrls.mergeToMultiHost(endpoints);
      return new JdbcEndpointManager(
          java.util.Collections.singletonList(merged),
          JdbcEndpointManager.Strategy.MULTI_HOST,
          config.getConnectionRetries(),
          config.getConnectionRetryDelayMs());
    }
    return new JdbcEndpointManager(endpoints, strategy, config.getConnectionRetries(),
        config.getConnectionRetryDelayMs());
  }

  /** First configured endpoint (backward compatible). */
  public static JdbcConnectionInfo resolve(ExperimentConfig config) throws Exception {
    return resolveManager(config).primaryEndpoint();
  }

  public static Connection open(JdbcConnectionInfo info) throws Exception {
    Class.forName(info.getDriverClass());
    return DriverManager.getConnection(info.getUrl(), info.getUser(), info.getPassword());
  }

  public static Connection open(JdbcEndpointManager manager) throws Exception {
    return manager.openConnection();
  }

  private static JdbcConnectionInfo resolveFromProperties(ExperimentConfig config) throws Exception {
    String propsFile = PropertiesFileResolver.resolve(config.getDriver().getPropertiesFile());
    Properties props = new Properties();
    try (FileInputStream in = new FileInputStream(propsFile)) {
      props.load(in);
    }
    return new JdbcConnectionInfo(
        props.getProperty("driver"),
        props.getProperty("conn"),
        props.getProperty("user"),
        props.getProperty("password", ""));
  }
}
