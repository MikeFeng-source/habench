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

import java.io.File;
import java.io.FileNotFoundException;

public final class PropertiesFileResolver {
  private PropertiesFileResolver() {}

  public static String resolve(String path) throws FileNotFoundException {
    String name = (path == null || path.trim().isEmpty()) ? "props.postgresql" : path.trim();

    File direct = new File(name);
    if (direct.isFile()) {
      return direct.getAbsolutePath();
    }

    String runDir = System.getProperty("habench.run.dir");
    if (runDir != null && !runDir.isEmpty()) {
      File inRun = new File(runDir, name);
      if (inRun.isFile()) {
        return inRun.getAbsolutePath();
      }
    }

    File base = new File(System.getProperty("user.dir"));
    for (int up = 0; up <= 4 && base != null; up++) {
      File candidate = new File(base, name);
      if (candidate.isFile()) {
        return candidate.getAbsolutePath();
      }
      base = base.getParentFile();
    }

    throw new FileNotFoundException("properties file not found: " + name
        + " (cwd=" + System.getProperty("user.dir") + ")");
  }
}
