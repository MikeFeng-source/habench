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

package com.github.habench.bench.tsbs.generate;

import com.github.habench.bench.tsbs.TsbsTarget;
import com.github.habench.bench.tsbs.serialize.KaiwudbSerializer;
import com.github.habench.bench.tsbs.serialize.TdengineSerializer;
import com.github.habench.bench.tsbs.serialize.TsbsSerializer;
import com.github.habench.control.experiment.TsbsConfig;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

/** Generates TSBS data files in-process (no external Go binary). */
public final class TsbsDataGenerator {
  private TsbsDataGenerator() {}

  public static void generate(TsbsConfig cfg, TsbsTarget target, File outputFile) throws Exception {
    if (!"cpu-only".equalsIgnoreCase(cfg.getUseCase())) {
      throw new IllegalArgumentException(
          "Java TSBS generator currently supports use-case cpu-only only, got: "
              + cfg.getUseCase());
    }
  CpuOnlySimulator sim = new CpuOnlySimulator(
        cfg.getScale(),
        cfg.getSeed(),
        cfg.getTimestampStart(),
        cfg.getTimestampEnd(),
        cfg.getLogInterval(),
        resolveOrderQuantity(cfg));
    TsbsSerializer serializer = newSerializer(target, cfg.getColumns());
    File parent = outputFile.getParentFile();
    if (parent != null) {
      parent.mkdirs();
    }
    try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(
        new FileOutputStream(outputFile), StandardCharsets.UTF_8))) {
      sim.forEachPoint(point -> {
        try {
          serializer.serialize(point, writer);
        } catch (Exception e) {
          throw new IllegalStateException("serialize failed: " + e.getMessage(), e);
        }
      });
      serializer.flush(writer);
    }
  }

  private static TsbsSerializer newSerializer(TsbsTarget target, int columns) {
    if (target.isKaiwudb() || target == TsbsTarget.POSTGRESQL
        || target == TsbsTarget.IOTDB || target == TsbsTarget.INFLUXDB) {
      return new KaiwudbSerializer(columns);
    }
    if (target == TsbsTarget.TDENGINE) {
      return new TdengineSerializer();
    }
    throw new IllegalArgumentException("unsupported target: " + target);
  }

  private static int resolveOrderQuantity(TsbsConfig cfg) {
    if (cfg.getOrderQuantity() > 0) {
      return cfg.getOrderQuantity();
    }
    return cfg.getWorkers() > 0 ? cfg.getWorkers() : cfg.getScale();
  }
}
