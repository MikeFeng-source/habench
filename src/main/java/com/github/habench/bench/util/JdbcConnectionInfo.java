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

import com.github.habench.control.experiment.ConnectionEndpoint;

public final class JdbcConnectionInfo {
  private final String name;
  private final String driverClass;
  private final String url;
  private final String user;
  private final String password;
  private final String role;
  private final String failover;

  public JdbcConnectionInfo(String driverClass, String url, String user, String password) {
    this("", driverClass, url, user, password, "primary", "on-error");
  }

  public JdbcConnectionInfo(String name, String driverClass, String url, String user,
      String password, String role, String failover) {
    this.name = name != null ? name : "";
    this.driverClass = driverClass;
    this.url = url;
    this.user = user;
    this.password = password != null ? password : "";
    this.role = role != null && !role.isEmpty() ? role : "primary";
    this.failover = failover != null && !failover.isEmpty() ? failover : "on-error";
  }

  public static JdbcConnectionInfo fromEndpoint(ConnectionEndpoint endpoint) {
    return new JdbcConnectionInfo(
        endpoint.getName(),
        endpoint.getDriver(),
        endpoint.getUrl(),
        endpoint.getUser(),
        endpoint.getPassword() != null ? endpoint.getPassword() : "",
        endpoint.getRole(),
        endpoint.getFailover());
  }

  public String getName() {
    return name;
  }

  public String getDriverClass() {
    return driverClass;
  }

  public String getUrl() {
    return url;
  }

  public String getUser() {
    return user;
  }

  public String getPassword() {
    return password;
  }

  public String getRole() {
    return role;
  }

  public String getFailover() {
    return failover;
  }

  public boolean isFailoverEnabled() {
    return !"never".equalsIgnoreCase(failover);
  }

  public boolean isPrimaryRole() {
    return role == null || role.isEmpty() || "primary".equalsIgnoreCase(role);
  }
}
