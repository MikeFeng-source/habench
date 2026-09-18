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

package com.github.habench.bench.tpcc;

import java.util.concurrent.atomic.AtomicLong;

import com.github.habench.bench.util.JdbcEndpointManager;

/**
 * Orchestrated TPC-C HA: shared multi-endpoint JDBC manager + soft-reconnect generation
 * so SUT threads can evacuate a killed TiDB node without sticking to props.conn alone.
 */
public final class TpccJdbcRuntime {
  private static volatile JdbcEndpointManager endpoints;
  private static final AtomicLong reconnectGeneration = new AtomicLong(0);

  private TpccJdbcRuntime() {}

  public static void bind(JdbcEndpointManager manager) {
    endpoints = manager;
    reconnectGeneration.set(0L);
  }

  public static void clear() {
    endpoints = null;
    reconnectGeneration.set(0L);
  }

  public static JdbcEndpointManager endpoints() {
    return endpoints;
  }

  /** Bump generation so each SUT reconnects on its next loop. */
  public static void requestSoftReconnect() {
    reconnectGeneration.incrementAndGet();
  }

  public static long reconnectGeneration() {
    return reconnectGeneration.get();
  }
}
