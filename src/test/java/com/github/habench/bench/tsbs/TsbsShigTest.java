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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.habench.bench.tsbs.generate.TsbsDataGenerator;
import com.github.habench.bench.tsbs.load.InfluxdbLoader;
import com.github.habench.control.experiment.TsbsConfig;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

class TsbsShigTest {

  @Test
  void deviceIdsMapOntoTheThreeTables() {
    assertEquals("cpu", ShigSchema.tableForDevice("host_0"));
    assertEquals("cnc", ShigSchema.tableForDevice("cnc_host_0"));
    assertEquals("electmeter", ShigSchema.tableForDevice("electmeter_host_12"));
    assertEquals("tighten", ShigSchema.tableForDevice("tighten_host_3"));
    assertEquals("cnc_host_0", ShigSchema.deviceId("cnc", "host_0"));
    assertEquals("host_0", ShigSchema.deviceId("cpu", "host_0"));
  }

  @Test
  void generatorWritesThreeSeries(@TempDir Path dir) throws Exception {
    TsbsConfig cfg = sample();
    cfg.setUseCase("shig");
    cfg.setTarget("kaiwudb2.0");
    Path out = dir.resolve("shig.dat");
    TsbsDataGenerator.generate(cfg, TsbsTarget.KAIWUDB2_0, out.toFile());
    String text = new String(Files.readAllBytes(out), StandardCharsets.UTF_8);
    assertTrue(text.contains("3,cnc,cnc_host_0,"));
    assertTrue(text.contains("3,electmeter,electmeter_host_0,"));
    assertTrue(text.contains("3,tighten,tighten_host_0,"));
    assertTrue(text.contains("\n1,cnc_host_0,"));
  }

  @Test
  void cpuOnlyDeviceNameStaysUnprefixed(@TempDir Path dir) throws Exception {
    TsbsConfig cfg = sample();
    Path out = dir.resolve("cpu.dat");
    TsbsDataGenerator.generate(cfg, TsbsTarget.KAIWUDB2_0, out.toFile());
    String first = Files.readAllLines(out).get(0);
    assertTrue(first.startsWith("3,cpu,host_0,"));
    assertTrue(first.contains("'host_0'"));
  }

  @Test
  void influxLineUsesSeriesName() {
    String insert = "(1451606400000,90,1000,10,1,30,0,4,20,100,1,'cnc_host_0')";
    String tags = "('cnc_host_0','us-east-1','us-east-1a','1','Ubuntu16.04LTS','x64','SF','1','0','production')";
    String lp = InfluxdbLoader.toLineProtocol(insert, tags, 10, "cnc");
    assertTrue(lp.startsWith("cnc,hostname=cnc_host_0,"));
    assertTrue(lp.contains("sp_override=90i"));
    assertTrue(lp.contains("status_code=1i"));
  }

  @Test
  void postgresqlRejectsShig() {
    TsbsConfig cfg = sample();
    cfg.setUseCase("shig");
    assertThrows(IllegalArgumentException.class,
        () -> TsbsDataGenerator.generate(cfg, TsbsTarget.POSTGRESQL, new java.io.File("unused.dat")));
  }

  private static TsbsConfig sample() {
    TsbsConfig cfg = new TsbsConfig();
    cfg.setUseCase("cpu-only");
    cfg.setScale(1);
    cfg.setSeed(1);
    cfg.setColumns(10);
    cfg.setOrderQuantity(1);
    cfg.setTimestampStart("2016-01-01T00:00:00Z");
    cfg.setTimestampEnd("2016-01-01T00:00:20Z");
    cfg.setLogInterval("10s");
    return cfg;
  }
}
