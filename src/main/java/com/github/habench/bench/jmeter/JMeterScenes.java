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

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** First-class kwjdbc-svt industry scene ids (also {@link com.github.habench.bench.spi.LoadDriver#id()}). */
public final class JMeterScenes {
  public static final String SHIG = "shig";
  public static final String BAOGUANG = "baoguang";
  public static final String DIGITAL_ENT = "digital_ent";
  public static final String PIPEC = "pipec";
  public static final String SGCC = "sgcc";

  private static final Set<String> ALL = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
      SHIG, BAOGUANG, DIGITAL_ENT, PIPEC, SGCC)));

  private JMeterScenes() {}

  public static Set<String> all() {
    return ALL;
  }

  public static boolean isJmeterScene(String type) {
    return type != null && ALL.contains(type.trim().toLowerCase(Locale.ROOT));
  }

  public static String normalize(String type) {
    if (type == null) {
      throw new IllegalArgumentException("jmeter scene type is required");
    }
    String id = type.trim().toLowerCase(Locale.ROOT);
    if (!ALL.contains(id)) {
      throw new IllegalArgumentException("unknown jmeter scene: " + type + " (expected one of " + ALL + ")");
    }
    return id;
  }

  /** Default timeseries database name used inside plan.jmx for the scene. */
  public static String defaultDbName(String scene) {
    String id = normalize(scene);
    if (DIGITAL_ENT.equals(id)) {
      return "db_digital_ent";
    }
    if (BAOGUANG.equals(id)) {
      return "db_baoguang";
    }
    if (PIPEC.equals(id)) {
      return "db_pipec";
    }
    if (SGCC.equals(id)) {
      return "db_sgcc";
    }
    return "db_shig";
  }
}
