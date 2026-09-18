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

package com.github.habench.control.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExperimentPathResolverTest {

  @TempDir
  Path temp;

  @Test
  void resolvesRelativeYamlUnderRoot() throws Exception {
    Path profiles = temp.resolve("profiles");
    Files.createDirectories(profiles);
    Path yaml = profiles.resolve("demo.yaml");
    Files.write(yaml, "experiment:\n  name: demo\n".getBytes(StandardCharsets.UTF_8));

    Path resolved = ExperimentPathResolver.resolveExperimentFile("profiles/demo.yaml", temp);
    assertEquals(yaml.toAbsolutePath().normalize(), resolved);
  }

  @Test
  void rejectsPathEscape() throws Exception {
    Path profiles = temp.resolve("profiles");
    Files.createDirectories(profiles);
    Files.write(profiles.resolve("ok.yaml"), "x".getBytes(StandardCharsets.UTF_8));
    Path outside = temp.getParent().resolve("secret.yaml");
    Files.write(outside, "secret".getBytes(StandardCharsets.UTF_8));

    IOException ex = assertThrows(IOException.class,
        () -> ExperimentPathResolver.resolveExperimentFile("../secret.yaml", temp));
    assertTrue(ex.getMessage().contains("outside sandbox"));
  }

  @Test
  void rejectsNonYaml() throws Exception {
    Files.write(temp.resolve("notes.txt"), "x".getBytes(StandardCharsets.UTF_8));
    assertThrows(IOException.class,
        () -> ExperimentPathResolver.resolveExperimentFile("notes.txt", temp));
  }

  @Test
  void acceptsAbsolutePathInsideRoot() throws Exception {
    Path yaml = temp.resolve("in.yaml");
    Files.write(yaml, "x".getBytes(StandardCharsets.UTF_8));
    Path resolved = ExperimentPathResolver.resolveExperimentFile(yaml.toAbsolutePath().toString(), temp);
    assertEquals(yaml.toAbsolutePath().normalize(), resolved);
  }
}
