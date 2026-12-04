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

package com.github.habench.bench.jmeter;

import java.io.File;

import com.github.habench.control.experiment.JmeterConfig;

/** Resolves JMeter home, vendored kwjdbc-svt root, plan.jmx, and seed paths. */
public final class JMeterPaths {
  private static final String[] DEFAULT_JMETER_HOMES = new String[] {
      "/home/blackhole/tools/apache-jmeter-5.6.3",
      "/usr/local/lib/apache-jmeter-5.6.3",
      "/opt/apache-jmeter-5.6.3"
  };

  private JMeterPaths() {}

  public static File resolveRepoRoot() {
    String home = System.getenv("HABENCH_HOME");
    if (home != null && !home.trim().isEmpty()) {
      File f = new File(home.trim());
      if (looksLikeRepo(f)) {
        return f.getAbsoluteFile();
      }
    }
    File cwd = new File(System.getProperty("user.dir", ".")).getAbsoluteFile();
    File cur = cwd;
    for (int i = 0; i < 8 && cur != null; i++) {
      if (looksLikeRepo(cur)) {
        return cur;
      }
      // target/run → repo root
      if ("run".equals(cur.getName()) && cur.getParentFile() != null
          && "target".equals(cur.getParentFile().getName())) {
        File root = cur.getParentFile().getParentFile();
        if (looksLikeRepo(root)) {
          return root;
        }
      }
      cur = cur.getParentFile();
    }
    return cwd;
  }

  private static boolean looksLikeRepo(File f) {
    return f != null && f.isDirectory()
        && new File(f, "pom.xml").isFile()
        && new File(f, "third_party/kwjdbc-svt").isDirectory();
  }

  public static File resolveScenarioRoot(JmeterConfig cfg) {
    if (cfg != null && cfg.getScenarioRoot() != null && !cfg.getScenarioRoot().trim().isEmpty()) {
      return new File(cfg.getScenarioRoot().trim()).getAbsoluteFile();
    }
    return new File(resolveRepoRoot(), "third_party/kwjdbc-svt").getAbsoluteFile();
  }

  public static File resolveJmeterHome(JmeterConfig cfg) {
    if (cfg != null && cfg.getHome() != null && !cfg.getHome().trim().isEmpty()) {
      return new File(cfg.getHome().trim()).getAbsoluteFile();
    }
    String env = System.getenv("JMETER_HOME");
    if (env != null && !env.trim().isEmpty()) {
      File f = new File(env.trim());
      if (jmeterBin(f).isFile()) {
        return f.getAbsoluteFile();
      }
    }
    for (String path : DEFAULT_JMETER_HOMES) {
      File f = new File(path);
      if (jmeterBin(f).isFile()) {
        return f.getAbsoluteFile();
      }
    }
    throw new IllegalStateException(
        "JMeter home not found: set experiment.driver.jmeter.home or JMETER_HOME "
            + "(expected apache-jmeter-5.6.3 with bin/jmeter)");
  }

  public static File jmeterBin(File home) {
    File sh = new File(home, "bin/jmeter");
    if (sh.isFile()) {
      return sh;
    }
    return new File(home, "bin/jmeter.sh");
  }

  public static File resolveJmx(JmeterConfig cfg, String scene) {
    if (cfg != null && cfg.getJmxFile() != null && !cfg.getJmxFile().trim().isEmpty()) {
      return new File(cfg.getJmxFile().trim()).getAbsoluteFile();
    }
    File root = resolveScenarioRoot(cfg);
    return new File(root, "scenarios/" + scene + "/plans/plan.jmx").getAbsoluteFile();
  }

  public static File resolveSeedConfPath(JmeterConfig cfg) {
    if (cfg != null && cfg.getSeedConfPath() != null && !cfg.getSeedConfPath().trim().isEmpty()) {
      return new File(cfg.getSeedConfPath().trim()).getAbsoluteFile();
    }
    return new File(resolveScenarioRoot(cfg), "resources").getAbsoluteFile();
  }

  public static File resolveLibDir(JmeterConfig cfg) {
    return new File(resolveScenarioRoot(cfg), "lib").getAbsoluteFile();
  }

  public static File resolveSetupScript(JmeterConfig cfg, String scene) {
    return new File(resolveSeedConfPath(cfg), "db_" + scene + "/setup.sh").getAbsoluteFile();
  }

  public static File resolveResultDir(JmeterConfig cfg, String scene) {
    if (cfg != null && cfg.getResultDir() != null && !cfg.getResultDir().trim().isEmpty()) {
      return new File(cfg.getResultDir().trim()).getAbsoluteFile();
    }
    return new File(resolveRepoRoot(), "target/run/jmeter-results/" + scene).getAbsoluteFile();
  }
}
