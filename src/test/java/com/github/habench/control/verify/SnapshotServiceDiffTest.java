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

package com.github.habench.control.verify;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class SnapshotServiceDiffTest {

  @Test
  void diffsSharedAndExtraTables() {
    Map<String, Long> base = new LinkedHashMap<String, Long>();
    base.put("a", 10L);
    base.put("b", 20L);
    Map<String, Long> post = new LinkedHashMap<String, Long>();
    post.put("a", 12L);
    post.put("c", 5L);

    List<SnapshotDiff> diffs = new SnapshotService().diff(
        new DataSnapshot(1L, base), new DataSnapshot(2L, post));

    assertEquals(3, diffs.size());
    assertEquals(2, diffs.get(0).getDelta());
    assertEquals(-20, diffs.get(1).getDelta());
    assertEquals(5, diffs.get(2).getDelta());
  }
}
