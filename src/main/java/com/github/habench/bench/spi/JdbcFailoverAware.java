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

package com.github.habench.bench.spi;

import com.github.habench.bench.util.JdbcEndpointManager;

/**
 * Drivers that own a multi-endpoint {@link JdbcEndpointManager} and support reactive JDBC
 * failover after connection errors.
 *
 * <p>HA inject does <b>not</b> call {@link #softReconnectWorkers()}; workers reconnect only when
 * they hit a dead connection (real-client behaviour). Soft-reconnect remains available for
 * optional quiesce/resume paths.
 */
public interface JdbcFailoverAware {
  JdbcEndpointManager jdbcEndpoints();

  /**
   * Ask workers to drop current connections and reopen.
   * Not invoked on chaos inject; preferred path is error-driven reconnect.
   */
  void softReconnectWorkers();
}
