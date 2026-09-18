package com.github.habench.ui.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.github.habench.control.ExperimentService;
import com.github.habench.control.config.ExperimentPathResolver;
import com.github.habench.control.config.ExperimentYamlLoader;
import com.github.habench.control.experiment.ExperimentConfig;
import com.github.habench.ui.JsonUtil;

/**
 * Starts an experiment from a YAML path sandboxed under the experiment root.
 * Used by {@code runExperiment.sh} when the UI server is already running so metrics
 * and experiment state stay in the same JVM.
 */
public class ExperimentStartYamlServlet extends HttpServlet {
  private static final long serialVersionUID = 1L;

  @Override
  protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    resp.setContentType("application/json;charset=UTF-8");
    resp.setCharacterEncoding("UTF-8");

    try {
      Map<String, Object> body = JsonUtil.fromJson(JsonUtil.readBody(req.getReader()), Map.class);
      if (body == null || body.get("file") == null) {
        writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "request body must contain file");
        return;
      }
      String file = String.valueOf(body.get("file")).trim();
      if (file.isEmpty()) {
        writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "file must not be empty");
        return;
      }

      Path resolved = ExperimentPathResolver.resolveExperimentFile(file);
      ExperimentConfig config = ExperimentYamlLoader.load(resolved.toString());
      Map<String, Object> result = ExperimentService.getInstance().start(config);
      boolean started = Boolean.TRUE.equals(result.get("started"));
      int status = started ? HttpServletResponse.SC_ACCEPTED : HttpServletResponse.SC_CONFLICT;
      result.put("file", file);
      result.put("resolved", resolved.toString());
      result.put("sandbox_root", ExperimentPathResolver.resolveRoot().toString());
      resp.setStatus(status);
      resp.getOutputStream().write(JsonUtil.toJson(result).getBytes(StandardCharsets.UTF_8));
    } catch (Exception e) {
      writeError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
    }
  }

  private static void writeError(HttpServletResponse resp, int status, String message) throws IOException {
    resp.setStatus(status);
    resp.getOutputStream().write(
        JsonUtil.toJson(java.util.Collections.singletonMap("error", message))
            .getBytes(StandardCharsets.UTF_8));
  }
}
