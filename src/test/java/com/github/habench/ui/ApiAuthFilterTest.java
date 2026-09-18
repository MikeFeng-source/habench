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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletRequestWrapper;

import org.junit.jupiter.api.Test;

class ApiAuthFilterTest {

  @Test
  void protectsOnlyExperimentWritePosts() {
    assertTrue(ApiAuthFilter.isProtectedWrite(req("POST", "/api/experiments/start", null)));
    assertTrue(ApiAuthFilter.isProtectedWrite(req("POST", "/api/experiments/start-yaml", null)));
    assertTrue(ApiAuthFilter.isProtectedWrite(req("POST", "/api/experiments/ingest", null)));
    assertTrue(ApiAuthFilter.isProtectedWrite(req("POST", "/api/metrics/ingest", null)));
    assertFalse(ApiAuthFilter.isProtectedWrite(req("GET", "/api/experiments/status", null)));
    assertFalse(ApiAuthFilter.isProtectedWrite(req("POST", "/api/ts/query", null)));
  }

  @Test
  void extractsBearerAndCustomHeader() {
    Map<String, String> bearer = new HashMap<String, String>();
    bearer.put("Authorization", "Bearer abc");
    assertEquals("abc", ApiAuthFilter.extractToken(req("POST", "/api/experiments/start", bearer)));

    Map<String, String> custom = new HashMap<String, String>();
    custom.put(ApiAuthFilter.HEADER_TOKEN, "xyz");
    assertEquals("xyz", ApiAuthFilter.extractToken(req("POST", "/api/experiments/start", custom)));
  }

  private static HttpServletRequest req(String method, String uri, Map<String, String> headers) {
    final Map<String, String> hdrs = headers != null ? headers : Collections.<String, String>emptyMap();
    return new HttpServletRequestWrapper(DummyRequest.INSTANCE) {
      @Override
      public String getMethod() {
        return method;
      }

      @Override
      public String getRequestURI() {
        return uri;
      }

      @Override
      public String getContextPath() {
        return "";
      }

      @Override
      public String getHeader(String name) {
        for (Map.Entry<String, String> e : hdrs.entrySet()) {
          if (e.getKey().equalsIgnoreCase(name)) {
            return e.getValue();
          }
        }
        return null;
      }

      @Override
      public Enumeration<String> getHeaderNames() {
        return Collections.enumeration(hdrs.keySet());
      }
    };
  }

  /** Minimal non-null request for HttpServletRequestWrapper. */
  private enum DummyRequest implements HttpServletRequest {
    INSTANCE;

    @Override public Object getAttribute(String name) { return null; }
    @Override public Enumeration<String> getAttributeNames() { return Collections.emptyEnumeration(); }
    @Override public String getCharacterEncoding() { return "UTF-8"; }
    @Override public void setCharacterEncoding(String env) { }
    @Override public int getContentLength() { return 0; }
    @Override public long getContentLengthLong() { return 0; }
    @Override public String getContentType() { return null; }
    @Override public javax.servlet.ServletInputStream getInputStream() { return null; }
    @Override public String getParameter(String name) { return null; }
    @Override public Enumeration<String> getParameterNames() { return Collections.emptyEnumeration(); }
    @Override public String[] getParameterValues(String name) { return null; }
    @Override public Map<String, String[]> getParameterMap() { return Collections.emptyMap(); }
    @Override public String getProtocol() { return "HTTP/1.1"; }
    @Override public String getScheme() { return "http"; }
    @Override public String getServerName() { return "localhost"; }
    @Override public int getServerPort() { return 8080; }
    @Override public java.io.BufferedReader getReader() { return null; }
    @Override public String getRemoteAddr() { return "127.0.0.1"; }
    @Override public String getRemoteHost() { return "localhost"; }
    @Override public void setAttribute(String name, Object o) { }
    @Override public void removeAttribute(String name) { }
    @Override public java.util.Locale getLocale() { return java.util.Locale.ROOT; }
    @Override public Enumeration<java.util.Locale> getLocales() { return Collections.emptyEnumeration(); }
    @Override public boolean isSecure() { return false; }
    @Override public javax.servlet.RequestDispatcher getRequestDispatcher(String path) { return null; }
    @Override public String getRealPath(String path) { return null; }
    @Override public int getRemotePort() { return 0; }
    @Override public String getLocalName() { return "localhost"; }
    @Override public String getLocalAddr() { return "127.0.0.1"; }
    @Override public int getLocalPort() { return 8080; }
    @Override public javax.servlet.ServletContext getServletContext() { return null; }
    @Override public javax.servlet.AsyncContext startAsync() { return null; }
    @Override public javax.servlet.AsyncContext startAsync(javax.servlet.ServletRequest r, javax.servlet.ServletResponse s) { return null; }
    @Override public boolean isAsyncStarted() { return false; }
    @Override public boolean isAsyncSupported() { return false; }
    @Override public javax.servlet.AsyncContext getAsyncContext() { return null; }
    @Override public javax.servlet.DispatcherType getDispatcherType() { return javax.servlet.DispatcherType.REQUEST; }
    @Override public String getAuthType() { return null; }
    @Override public javax.servlet.http.Cookie[] getCookies() { return null; }
    @Override public long getDateHeader(String name) { return -1; }
    @Override public String getHeader(String name) { return null; }
    @Override public Enumeration<String> getHeaders(String name) { return Collections.emptyEnumeration(); }
    @Override public Enumeration<String> getHeaderNames() { return Collections.emptyEnumeration(); }
    @Override public int getIntHeader(String name) { return -1; }
    @Override public String getMethod() { return "GET"; }
    @Override public String getPathInfo() { return null; }
    @Override public String getPathTranslated() { return null; }
    @Override public String getContextPath() { return ""; }
    @Override public String getQueryString() { return null; }
    @Override public String getRemoteUser() { return null; }
    @Override public boolean isUserInRole(String role) { return false; }
    @Override public java.security.Principal getUserPrincipal() { return null; }
    @Override public String getRequestedSessionId() { return null; }
    @Override public String getRequestURI() { return "/"; }
    @Override public StringBuffer getRequestURL() { return new StringBuffer("http://localhost/"); }
    @Override public String getServletPath() { return ""; }
    @Override public javax.servlet.http.HttpSession getSession(boolean create) { return null; }
    @Override public javax.servlet.http.HttpSession getSession() { return null; }
    @Override public String changeSessionId() { return null; }
    @Override public boolean isRequestedSessionIdValid() { return false; }
    @Override public boolean isRequestedSessionIdFromCookie() { return false; }
    @Override public boolean isRequestedSessionIdFromURL() { return false; }
    @Override public boolean isRequestedSessionIdFromUrl() { return false; }
    @Override public boolean authenticate(javax.servlet.http.HttpServletResponse response) { return false; }
    @Override public void login(String username, String password) { }
    @Override public void logout() { }
    @Override public java.util.Collection<javax.servlet.http.Part> getParts() { return Collections.emptyList(); }
    @Override public javax.servlet.http.Part getPart(String name) { return null; }
    @Override public <T extends javax.servlet.http.HttpUpgradeHandler> T upgrade(Class<T> handlerClass) { return null; }
  }
}
