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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.habench.bench.util.JdbcConnectionErrors;

import java.sql.SQLException;

class TsbsLoopTimeShiftTest {

  @Test
  void shiftsLeadingEpochInValueTuple() {
    String in = "(1451606400000,33,97,'host_0')";
    String out = TsbsLoopTimeShift.shiftLeadingEpochMs(in, 86_400_000L);
    assertEquals("(1451692800000,33,97,'host_0')", out);
  }

  @Test
  void loopPassUsesConfigWindowSpan() {
    TsbsConfig cfg = new TsbsConfig();
    cfg.setTimestampStart("2016-01-01T00:00:00Z");
    cfg.setTimestampEnd("2016-01-02T00:00:00Z");
    assertEquals(86_400_000L, TsbsLoopTimeShift.windowSpanMs(cfg));
    assertEquals(0L, TsbsLoopTimeShift.shiftForLoopPass(cfg, 0));
    assertEquals(86_400_000L, TsbsLoopTimeShift.shiftForLoopPass(cfg, 1));
    assertEquals(172_800_000L, TsbsLoopTimeShift.shiftForLoopPass(cfg, 2));
  }

  @Test
  void iotdbFailToReconnectIsConnectionError() {
    assertTrue(JdbcConnectionErrors.isConnectionError(
        new SQLException("Fail to reconnect to server when executing INSERT INTO cpu")));
  }

  @Test
  void tdengineVnodeStoppedIsConnectionError() {
    assertTrue(JdbcConnectionErrors.isConnectionError(new SQLException(
        "TDengine ERROR (0x529): sql: INSERT INTO host_15 VALUES (...), desc: Vnode stopped")));
    assertTrue(JdbcConnectionErrors.isConnectionError(
        new SQLException("Vnode stopped", "HY000", 0x529)));
    assertTrue(JdbcConnectionErrors.isConnectionError(
        new SQLException("Sync leader is unreachable", "HY000", 0x903)));
    assertTrue(JdbcConnectionErrors.isConnectionError(new SQLException(
        "TDengine ERROR (0xb): sql: INSERT INTO host_96 VALUES (...), desc: Unable to establish connection")));
  }

  @Test
  void postgresIoReadTimeoutIsConnectionError() {
    assertTrue(JdbcConnectionErrors.isConnectionError(new SQLException(
        "An I/O error occurred while sending to the backend.", "08006", new java.net.SocketTimeoutException("Read timed out"))));
    assertTrue(JdbcConnectionErrors.isConnectionError(
        new SQLException("Read timed out")));
  }
}
