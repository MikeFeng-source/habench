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

package com.github.habench.bench.tsbs.serialize;

import com.github.habench.bench.tsbs.ShigSchema;
import com.github.habench.bench.tsbs.TsbsFormat;
import com.github.habench.bench.tsbs.generate.DevopsHost;
import com.github.habench.bench.tsbs.generate.TsbsPoint;

import java.io.IOException;
import java.io.Writer;
import java.util.HashSet;
import java.util.Set;

/**
 * Java port of {@code pkg/targets/kaiwudb2.0/serializer.go} (cpu-only path).
 */
public final class KaiwudbSerializer implements TsbsSerializer {
  private final int columns;
  private final Set<String> knownDevices = new HashSet<String>();

  public KaiwudbSerializer(int columns) {
    if (columns <= 0 || columns % 10 != 0) {
      throw new IllegalArgumentException("columns must be a positive multiple of 10");
    }
    this.columns = columns;
  }

  @Override
  public void serialize(TsbsPoint point, Writer out) throws IOException {
    DevopsHost host = point.getHost();
    String measurement = point.getMeasurement() == null || point.getMeasurement().isEmpty()
        ? "cpu" : point.getMeasurement();
    String subTable = ShigSchema.deviceId(measurement, host.getName());
    if (!knownDevices.contains(subTable)) {
      knownDevices.add(subTable);
      out.write(TsbsFormat.CREATE_TABLE + "," + measurement + "," + subTable + ",(");
      quote(out, subTable);
      out.write(',');
      quote(out, host.getRegion());
      out.write(',');
      quote(out, host.getDatacenter());
      out.write(',');
      quote(out, host.getRack());
      out.write(',');
      quote(out, host.getOs());
      out.write(',');
      quote(out, host.getArch());
      out.write(',');
      quote(out, host.getTeam());
      out.write(',');
      quote(out, host.getService());
      out.write(',');
      quote(out, host.getServiceVersion());
      out.write(',');
      quote(out, host.getServiceEnvironment());
      out.write(")\n");
    }

    int repeats = columns / 10;
    int fieldCount = repeats * point.getFieldValues().length + 1;
    out.write(TsbsFormat.INSERT + "," + subTable + "," + fieldCount + ",(");
    out.write(Long.toString(point.getTimestampMs()));
    for (int r = 0; r < repeats; r++) {
      for (long value : point.getFieldValues()) {
        out.write(',');
        out.write(Long.toString(value));
      }
    }
    out.write(',');
    quote(out, subTable);
    out.write(")\n");
  }

  @Override
  public void flush(Writer out) {
    /* line-buffered */
  }

  private static void quote(Writer out, String value) throws IOException {
    out.write('\'');
    out.write(value);
    out.write('\'');
  }
}
