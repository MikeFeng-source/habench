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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Protects experiment write APIs when a UI token is configured.
 *
 * <p>Read APIs and static assets are unaffected. Loopback bind without a token
 * leaves writes open for local {@code runExperiment.sh} / browser use.
 */
public final class ApiAuthFilter implements Filter {
  public static final String HEADER_TOKEN = "X-Habench-Token";

  private final UiServerConfig config;

  public ApiAuthFilter(UiServerConfig config) {
    this.config = config;
  }

  @Override
  public void init(FilterConfig filterConfig) {
  }

  @Override
  public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
      throws IOException, ServletException {
    HttpServletRequest req = (HttpServletRequest) request;
    HttpServletResponse resp = (HttpServletResponse) response;

    if (isProtectedWrite(req) && config.writeApisRequireToken()) {
      String provided = extractToken(req);
      if (!config.tokenMatches(provided)) {
        resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        resp.setContentType("application/json;charset=UTF-8");
        resp.getOutputStream().write(JsonUtil.toJson(
            Collections.singletonMap("error",
                "write API requires Authorization: Bearer <token> or "
                    + HEADER_TOKEN + " header"))
            .getBytes(StandardCharsets.UTF_8));
        return;
      }
    }
    chain.doFilter(request, response);
  }

  @Override
  public void destroy() {
  }

  static boolean isProtectedWrite(HttpServletRequest req) {
    if (!"POST".equalsIgnoreCase(req.getMethod())) {
      return false;
    }
    String path = req.getRequestURI();
    if (path == null) {
      return false;
    }
    // strip context path if any
    String ctx = req.getContextPath();
    if (ctx != null && !ctx.isEmpty() && path.startsWith(ctx)) {
      path = path.substring(ctx.length());
    }
    return "/api/experiments/start".equals(path)
        || "/api/experiments/start-yaml".equals(path)
        || "/api/experiments/ingest".equals(path)
        || "/api/metrics/ingest".equals(path);
  }

  static String extractToken(HttpServletRequest req) {
    String header = req.getHeader(HEADER_TOKEN);
    if (header != null && !header.trim().isEmpty()) {
      return header.trim();
    }
    String auth = req.getHeader("Authorization");
    if (auth == null) {
      return null;
    }
    auth = auth.trim();
    if (auth.regionMatches(true, 0, "Bearer ", 0, 7)) {
      return auth.substring(7).trim();
    }
    return null;
  }
}
