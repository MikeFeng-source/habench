package com.github.habench.ui.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.github.habench.ui.JsonUtil;
import com.github.habench.control.chaos.ChaosScenarioCatalog;
import com.github.habench.control.chaos.DockerScenarioCatalog;

public class ChaosScenariosServlet extends HttpServlet {
  private static final long serialVersionUID = 1L;

  @Override
  protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    resp.setContentType("application/json;charset=UTF-8");
    resp.setCharacterEncoding("UTF-8");

    Map<String, Object> body = new LinkedHashMap<String, Object>();
    body.put("scenarios", ChaosScenarioCatalog.listForApi());
    body.put("docker_scenarios", DockerScenarioCatalog.listForApi());
    List<String> modes = Arrays.asList("noop", "command", "chaosblade", "docker");
    body.put("modes", modes);

    resp.getOutputStream().write(JsonUtil.toJson(body).getBytes(StandardCharsets.UTF_8));
  }
}
