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

package com.github.habench.smoke;

import java.nio.file.Path;

import com.github.habench.bench.tpcc.TpccSchemaBootstrap;
import com.github.habench.control.experiment.ConnectionEndpoint;

/** Smoke-test helpers for TPC-C schema bootstrap. */
final class TpccSmokeBootstrap {
  private TpccSmokeBootstrap() {}

  static Path writeProps(Path runDir, ConnectionEndpoint ep) throws Exception {
    return TpccSchemaBootstrap.writeMinimalProps(runDir, "props.tpcc-smoke",
        ep.getUrl(), ep.getUser(), ep.getPassword());
  }

  static void prepareSchemaAndData(Path propsFile, ConnectionEndpoint ep) throws Exception {
    TpccSchemaBootstrap.prepareSchemaAndData(propsFile.toAbsolutePath().toString(),
        ep.getUrl(), ep.getUser(), ep.getPassword());
  }
}
