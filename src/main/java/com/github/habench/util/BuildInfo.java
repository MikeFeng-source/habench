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

package com.github.habench.util;

import java.io.File;
import java.net.URL;
import java.security.CodeSource;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

/**
 * Captures which JAR (or classes directory) is loaded at process start so operators
 * can detect a stale UI process after {@code mvn package}.
 */
public final class BuildInfo {
  private static final long STARTED_AT_MS = System.currentTimeMillis();
  private static final String CODE_SOURCE;
  private static final long CODE_SOURCE_MTIME_MS;
  private static final String IMPLEMENTATION_VERSION;

  static {
    String source = "unknown";
    long mtime = -1L;
    String version = "unknown";
    try {
      CodeSource cs = BuildInfo.class.getProtectionDomain().getCodeSource();
      if (cs != null && cs.getLocation() != null) {
        URL loc = cs.getLocation();
        source = loc.toString();
        File file = urlToFile(loc);
        if (file != null && file.isFile()) {
          mtime = file.lastModified();
          try (JarFile jar = new JarFile(file)) {
            Manifest mf = jar.getManifest();
            if (mf != null) {
              Attributes attrs = mf.getMainAttributes();
              String v = attrs.getValue(Attributes.Name.IMPLEMENTATION_VERSION);
              if (v != null && !v.isEmpty()) {
                version = v;
              }
              String built = attrs.getValue("Build-Timestamp");
              if (built != null && !built.isEmpty()) {
                version = version + " built " + built;
              }
            }
          }
        } else if (file != null) {
          mtime = file.lastModified();
        }
      }
    } catch (Exception ignored) {
      // best-effort only
    }
    CODE_SOURCE = source;
    CODE_SOURCE_MTIME_MS = mtime;
    IMPLEMENTATION_VERSION = version;
  }

  private BuildInfo() {}

  public static Map<String, Object> snapshot() {
    Map<String, Object> map = new LinkedHashMap<String, Object>();
    map.put("started_at_ms", Long.valueOf(STARTED_AT_MS));
    map.put("code_source", CODE_SOURCE);
    map.put("code_source_mtime_ms", Long.valueOf(CODE_SOURCE_MTIME_MS));
    map.put("implementation_version", IMPLEMENTATION_VERSION);
    map.put("stale_hint",
        "After mvn package, restart runUIServer.sh so this process loads the new JAR.");
    if (CODE_SOURCE_MTIME_MS > 0) {
      File current = urlToFileSafe(CODE_SOURCE);
      if (current != null && current.isFile() && current.lastModified() > CODE_SOURCE_MTIME_MS) {
        map.put("jar_replaced_on_disk", Boolean.TRUE);
      } else {
        map.put("jar_replaced_on_disk", Boolean.FALSE);
      }
    }
    return map;
  }

  private static File urlToFileSafe(String source) {
    try {
      return urlToFile(new URL(source));
    } catch (Exception e) {
      return null;
    }
  }

  private static File urlToFile(URL loc) {
    try {
      if (!"file".equalsIgnoreCase(loc.getProtocol())) {
        return null;
      }
      return new File(loc.toURI());
    } catch (Exception e) {
      return new File(loc.getPath());
    }
  }
}
