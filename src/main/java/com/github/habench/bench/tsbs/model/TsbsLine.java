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

package com.github.habench.bench.tsbs.model;

/** One parsed line from a TSBS data file. */
public final class TsbsLine {
  private final char sqlType;
  private final String templateName;
  private final String device;
  private final int fieldCount;
  private final String sqlPayload;

  public TsbsLine(char sqlType, String templateName, String device, int fieldCount,
      String sqlPayload) {
    this.sqlType = sqlType;
    this.templateName = templateName;
    this.device = device;
    this.fieldCount = fieldCount;
    this.sqlPayload = sqlPayload;
  }

  public char getSqlType() {
    return sqlType;
  }

  public String getTemplateName() {
    return templateName;
  }

  public String getDevice() {
    return device;
  }

  public int getFieldCount() {
    return fieldCount;
  }

  public String getSqlPayload() {
    return sqlPayload;
  }
}
