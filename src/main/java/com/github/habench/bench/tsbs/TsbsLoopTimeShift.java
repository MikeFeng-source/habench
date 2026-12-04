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

package com.github.habench.bench.tsbs;

import com.github.habench.control.experiment.TsbsConfig;

import java.time.Instant;

/**
 * Advances insert timestamps across {@code loopData} passes so sustained TSBS HA
 * writes new time-series keys instead of upserting the same historical window.
 */
public final class TsbsLoopTimeShift {
  private TsbsLoopTimeShift() {}

  /**
   * Span of one generated file window ({@code timestampEnd - timestampStart}).
   * Loop pass {@code n} shifts by {@code n * spanMs} so ranges do not overlap.
   */
  public static long windowSpanMs(TsbsConfig cfg) {
    if (cfg == null) {
      return 86_400_000L;
    }
    long start = parseEpochMs(cfg.getTimestampStart());
    long end = parseEpochMs(cfg.getTimestampEnd());
    long span = end - start;
    return span > 0L ? span : 86_400_000L;
  }

  public static long shiftForLoopPass(TsbsConfig cfg, int loopPass) {
    if (loopPass <= 0) {
      return 0L;
    }
    return windowSpanMs(cfg) * (long) loopPass;
  }

  /**
   * Shift leading epoch-millis in a value tuple {@code (tsMs,...)} or bare {@code tsMs,...}.
   */
  public static String shiftLeadingEpochMs(String valueTuple, long shiftMs) {
    if (shiftMs == 0L || valueTuple == null || valueTuple.isEmpty()) {
      return valueTuple;
    }
    String t = valueTuple.trim();
    boolean paren = t.startsWith("(");
    int i = paren ? 1 : 0;
    while (i < t.length() && Character.isWhitespace(t.charAt(i))) {
      i++;
    }
    int j = i;
    while (j < t.length() && Character.isDigit(t.charAt(j))) {
      j++;
    }
    if (j == i) {
      return valueTuple;
    }
    long ts = Long.parseLong(t.substring(i, j));
    String shifted = Long.toString(ts + shiftMs);
    if (paren) {
      return "(" + shifted + t.substring(j);
    }
    return shifted + t.substring(j);
  }

  private static long parseEpochMs(String isoOrEpoch) {
    if (isoOrEpoch == null || isoOrEpoch.isEmpty()) {
      return 0L;
    }
    String s = isoOrEpoch.trim();
    if (s.chars().allMatch(Character::isDigit)) {
      return Long.parseLong(s);
    }
    return Instant.parse(s).toEpochMilli();
  }
}
