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

import com.github.habench.bench.tsbs.TsbsFormat;

/** Parses TSBS pseudo-CSV lines produced by KaiwuDB / TDengine serializers. */
public final class TsbsLineParser {
  private TsbsLineParser() {}

  public static TsbsLine parse(String line) {
    if (line == null || line.isEmpty()) {
      throw new IllegalArgumentException("empty TSBS line");
    }
    char sqlType = line.charAt(0);
    switch (sqlType) {
      case TsbsFormat.INSERT:
        return parseInsert(line);
      case TsbsFormat.CREATE_TABLE:
        return parseCreateTable(line);
      case TsbsFormat.CREATE_TEMPLATE:
        return parseCreateTemplate(line);
      default:
        throw new IllegalArgumentException("unknown TSBS line type: " + sqlType);
    }
  }

  private static TsbsLine parseInsert(String line) {
    int first = line.indexOf(',');
    int second = line.indexOf(',', first + 1);
    int third = line.indexOf(',', second + 1);
    if (first < 0 || second < 0 || third < 0) {
      throw new IllegalArgumentException("malformed insert line");
    }
    String device = line.substring(first + 1, second);
    int fieldCount = Integer.parseInt(line.substring(second + 1, third));
    String payload = line.substring(third + 1).trim();
    return new TsbsLine(TsbsFormat.INSERT, null, device, fieldCount, payload);
  }

  private static TsbsLine parseCreateTable(String line) {
    int first = line.indexOf(',');
    int second = line.indexOf(',', first + 1);
    int third = line.indexOf(',', second + 1);
    if (first < 0 || second < 0 || third < 0) {
      throw new IllegalArgumentException("malformed create-table line");
    }
    String template = line.substring(first + 1, second);
    String device = line.substring(second + 1, third);
    String payload = line.substring(third + 1).trim();
    return new TsbsLine(TsbsFormat.CREATE_TABLE, template, device, 0, payload);
  }

  private static TsbsLine parseCreateTemplate(String line) {
    int first = line.indexOf(',');
    int second = line.indexOf(',', first + 1);
    if (first < 0 || second < 0) {
      throw new IllegalArgumentException("malformed create-template line");
    }
    String template = line.substring(first + 1, second);
    String payload = line.substring(second + 1).trim();
    return new TsbsLine(TsbsFormat.CREATE_TEMPLATE, template, null, 0, payload);
  }
}
