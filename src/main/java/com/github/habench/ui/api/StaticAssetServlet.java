package com.github.habench.ui.api;

import java.io.IOException;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.github.habench.ui.JsonUtil;

public class StaticAssetServlet extends HttpServlet {
  private static final long serialVersionUID = 1L;

  private final String resourcePath;
  private final String contentType;

  public StaticAssetServlet(String resourcePath, String contentType) {
    this.resourcePath = resourcePath;
    this.contentType = contentType;
  }

  @Override
  protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    byte[] data = JsonUtil.loadClasspathResource(resourcePath);
    if (data == null) {
      resp.sendError(HttpServletResponse.SC_NOT_FOUND, resourcePath);
      return;
    }
    resp.setContentType(contentType);
    resp.setContentLength(data.length);
    resp.getOutputStream().write(data);
  }
}
