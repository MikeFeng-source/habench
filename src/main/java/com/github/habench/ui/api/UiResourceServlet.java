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

package com.github.habench.ui.api;

import java.io.IOException;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.github.habench.ui.JsonUtil;

/**
 * Serves webpack async chunks and other static files under classpath {@code ui/}.
 * Maps {@code /ui/<file>} and root {@code /<file>.js} (when {@code publicPath: auto}).
 */
public class UiResourceServlet extends HttpServlet {
  private static final long serialVersionUID = 1L;

  @Override
  protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    String resource = resolveResource(req);
    if (resource == null || resource.contains("..")) {
      resp.sendError(HttpServletResponse.SC_NOT_FOUND);
      return;
    }
    byte[] data = JsonUtil.loadClasspathResource(resource);
    if (data == null) {
      resp.sendError(HttpServletResponse.SC_NOT_FOUND, resource);
      return;
    }
    resp.setContentType(contentType(resource));
    resp.setContentLength(data.length);
    resp.getOutputStream().write(data);
  }

  private static String resolveResource(HttpServletRequest req) {
    String pathInfo = req.getPathInfo();
    String servletPath = req.getServletPath();
    if (pathInfo != null && !pathInfo.isEmpty() && !"/".equals(pathInfo)) {
      // Mapped as /ui/* → pathInfo = /recharts.xxxx.js
      String name = pathInfo.startsWith("/") ? pathInfo.substring(1) : pathInfo;
      if (name.isEmpty() || name.contains("/")) {
        return null;
      }
      return "ui/" + name;
    }
    if (servletPath != null && servletPath.endsWith(".js")) {
      // Mapped as /*.js or /bundle.js style — take last segment
      int slash = servletPath.lastIndexOf('/');
      String name = slash >= 0 ? servletPath.substring(slash + 1) : servletPath;
      if (name.isEmpty()) {
        return null;
      }
      return "ui/" + name;
    }
    return null;
  }

  private static String contentType(String resource) {
    if (resource.endsWith(".js")) {
      return "application/javascript";
    }
    if (resource.endsWith(".css")) {
      return "text/css;charset=UTF-8";
    }
    if (resource.endsWith(".map")) {
      return "application/json";
    }
    if (resource.endsWith(".html")) {
      return "text/html;charset=UTF-8";
    }
    return "application/octet-stream";
  }
}
