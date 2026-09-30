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

package com.github.habench.bench.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class JdbcSocketTimeoutsTest {

  @Test
  void mysqlReplacesExistingSocketTimeout() {
    String in =
        "jdbc:mysql://10.0.0.1:3306/test?useSSL=false&socketTimeout=120000&connectTimeout=2000";
    String out = JdbcSocketTimeouts.forDdl(in);
    assertTrue(out.contains("socketTimeout=0"));
    assertTrue(out.contains("connectTimeout=2000"));
    assertTrue(!out.contains("socketTimeout=120000"));
  }

  @Test
  void mysqlAppendsWhenMissing() {
    String in = "jdbc:mysql://127.0.0.1:4000/test?useSSL=false";
    assertEquals(
        "jdbc:mysql://127.0.0.1:4000/test?useSSL=false&socketTimeout=0",
        JdbcSocketTimeouts.forDdl(in));
  }

  @Test
  void postgresqlReplacesExisting() {
    String in =
        "jdbc:postgresql://h:5432/db?sslmode=disable&socketTimeout=30&connectTimeout=2";
    String out = JdbcSocketTimeouts.forDdl(in);
    assertTrue(out.contains("socketTimeout=0"));
    assertTrue(!out.contains("socketTimeout=30"));
  }

  @Test
  void postgresqlAppendsWhenNoQuery() {
    assertEquals(
        "jdbc:postgresql://h:5432/db?socketTimeout=0",
        JdbcSocketTimeouts.forDdl("jdbc:postgresql://h:5432/db"));
  }

  @Test
  void unknownUrlUnchanged() {
    String in = "jdbc:oracle:thin:@//h:1521/orcl";
    assertSame(in, JdbcSocketTimeouts.forDdl(in));
  }
}
