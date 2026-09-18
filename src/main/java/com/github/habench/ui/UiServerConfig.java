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

package com.github.habench.ui;

import java.net.InetAddress;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * UI listen / auth settings for phase-1 hardening.
 *
 * <ul>
 *   <li>Default bind {@code 127.0.0.1} (loopback-only)</li>
 *   <li>Non-loopback bind requires a non-empty token</li>
 *   <li>When a token is configured, write APIs require Bearer / X-Habench-Token</li>
 * </ul>
 */
public final class UiServerConfig {
  public static final String DEFAULT_BIND = "127.0.0.1";
  public static final int DEFAULT_PORT = 8080;
  public static final String ENV_BIND = "HABENCH_BIND";
  public static final String ENV_TOKEN = "HABENCH_UI_TOKEN";
  public static final String ENV_EXPERIMENT_ROOT = "HABENCH_EXPERIMENT_ROOT";

  private final String bindHost;
  private final int port;
  private final String token;
  private final Path metricsStorePath;

  public UiServerConfig(String bindHost, int port, String token, Path metricsStorePath) {
    this.bindHost = bindHost == null || bindHost.trim().isEmpty() ? DEFAULT_BIND : bindHost.trim();
    this.port = port > 0 ? port : DEFAULT_PORT;
    this.token = normalizeToken(token);
    this.metricsStorePath = metricsStorePath;
    validate();
  }

  public static UiServerConfig fromArgsAndEnv(String[] args) {
    String bind = firstNonEmpty(System.getenv(ENV_BIND), DEFAULT_BIND);
    int port = DEFAULT_PORT;
    String token = System.getenv(ENV_TOKEN);
    Path metricsStorePath = null;

    for (int i = 1; i < args.length; i++) {
      if ("--port".equals(args[i]) && i + 1 < args.length) {
        port = Integer.parseInt(args[++i]);
      } else if ("--bind".equals(args[i]) && i + 1 < args.length) {
        bind = args[++i];
      } else if ("--token".equals(args[i]) && i + 1 < args.length) {
        token = args[++i];
      } else if ("--metrics-store".equals(args[i]) && i + 1 < args.length) {
        metricsStorePath = java.nio.file.Paths.get(args[++i]);
      }
    }
    return new UiServerConfig(bind, port, token, metricsStorePath);
  }

  public void validate() {
    if (!isLoopbackBind() && !hasToken()) {
      throw new IllegalArgumentException(
          "non-loopback bind '" + bindHost + "' requires --token or env " + ENV_TOKEN);
    }
  }

  public String getBindHost() {
    return bindHost;
  }

  public int getPort() {
    return port;
  }

  public String getToken() {
    return token;
  }

  public Path getMetricsStorePath() {
    return metricsStorePath;
  }

  public boolean hasToken() {
    return token != null && !token.isEmpty();
  }

  public boolean isLoopbackBind() {
    return isLoopbackHost(bindHost);
  }

  /** Write APIs require a token whenever one is configured. */
  public boolean writeApisRequireToken() {
    return hasToken();
  }

  public boolean tokenMatches(String provided) {
    if (!hasToken()) {
      return true;
    }
    return token.equals(provided);
  }

  public Map<String, Object> publicAuthInfo() {
    Map<String, Object> map = new LinkedHashMap<String, Object>();
    map.put("bind", bindHost);
    map.put("loopback_bind", Boolean.valueOf(isLoopbackBind()));
    map.put("token_configured", Boolean.valueOf(hasToken()));
    map.put("write_apis_require_token", Boolean.valueOf(writeApisRequireToken()));
    return map;
  }

  public static boolean isLoopbackHost(String host) {
    if (host == null || host.trim().isEmpty()) {
      return true;
    }
    String h = host.trim();
    if ("127.0.0.1".equals(h) || "::1".equals(h) || "localhost".equalsIgnoreCase(h)) {
      return true;
    }
    try {
      InetAddress addr = InetAddress.getByName(h);
      return addr.isLoopbackAddress();
    } catch (Exception e) {
      return false;
    }
  }

  private static String normalizeToken(String token) {
    if (token == null) {
      return null;
    }
    String t = token.trim();
    return t.isEmpty() ? null : t;
  }

  private static String firstNonEmpty(String a, String b) {
    if (a != null && !a.trim().isEmpty()) {
      return a.trim();
    }
    return b;
  }
}
