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

import java.util.Random;

/** Simulated devops host (cpu-only subset). */
public final class DevopsHost {
  private static final String[] REGIONS = {
      "us-east-1", "us-west-1", "us-west-2", "eu-west-1", "eu-central-1",
      "ap-southeast-1", "ap-southeast-2", "ap-northeast-1", "sa-east-1"
  };
  private static final String[][] DATACENTERS = {
      {"us-east-1a", "us-east-1b", "us-east-1c", "us-east-1e"},
      {"us-west-1a", "us-west-1b"},
      {"us-west-2a", "us-west-2b", "us-west-2c"},
      {"eu-west-1a", "eu-west-1b", "eu-west-1c"},
      {"eu-central-1a", "eu-central-1b"},
      {"ap-southeast-1a", "ap-southeast-1b"},
      {"ap-southeast-2a", "ap-southeast-2b"},
      {"ap-northeast-1a", "ap-northeast-1c"},
      {"sa-east-1a", "sa-east-1b", "sa-east-1c"}
  };
  private static final String[] OS = {"Ubuntu16.10", "Ubuntu16.04LTS", "Ubuntu15.10"};
  private static final String[] ARCH = {"x64", "x86"};
  private static final String[] TEAM = {"SF", "NYC", "LON", "CHI"};
  private static final String[] ENV = {"production", "staging", "test"};

  private final String name;
  private final String region;
  private final String datacenter;
  private final String rack;
  private final String os;
  private final String arch;
  private final String team;
  private final String service;
  private final String serviceVersion;
  private final String serviceEnvironment;
  private final Random rng;

  public DevopsHost(int id, long seed) {
    Random base = new Random(seed ^ (id * 0x9E3779B97F4A7C15L));
    int regionIdx = base.nextInt(REGIONS.length);
    this.name = "host_" + id;
    this.region = REGIONS[regionIdx];
    this.datacenter = DATACENTERS[regionIdx][base.nextInt(DATACENTERS[regionIdx].length)];
    this.rack = String.valueOf(base.nextInt(100));
    this.os = OS[base.nextInt(OS.length)];
    this.arch = ARCH[base.nextInt(ARCH.length)];
    this.team = TEAM[base.nextInt(TEAM.length)];
    this.service = String.valueOf(base.nextInt(20));
    this.serviceVersion = String.valueOf(base.nextInt(2));
    this.serviceEnvironment = ENV[base.nextInt(ENV.length)];
    this.rng = new Random(seed ^ (id + 1L));
  }

  public String getName() {
    return name;
  }

  public String getRegion() {
    return region;
  }

  public String getDatacenter() {
    return datacenter;
  }

  public String getRack() {
    return rack;
  }

  public String getOs() {
    return os;
  }

  public String getArch() {
    return arch;
  }

  public String getTeam() {
    return team;
  }

  public String getService() {
    return service;
  }

  public String getServiceVersion() {
    return serviceVersion;
  }

  public String getServiceEnvironment() {
    return serviceEnvironment;
  }

  /** Ten CPU usage metrics (0–100), matching TSBS cpu-only fields. */
  public long[] nextCpuMetrics() {
    long[] values = new long[10];
    for (int i = 0; i < values.length; i++) {
      values[i] = Math.abs(rng.nextInt() % 101);
    }
    return values;
  }
}
