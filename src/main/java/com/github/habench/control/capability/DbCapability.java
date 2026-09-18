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

package com.github.habench.control.capability;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** One product entry from {@code config/db-capabilities.yaml}. */
public final class DbCapability {
  private final String id;
  private final String displayName;
  private final String topology;
  private final List<String> models;
  private final List<String> scenes;
  private final boolean transactionsEnabled;
  private final List<String> isolationLevels;
  private final boolean ha;
  private final boolean tsbsFormal;
  private final boolean tsbsImpl;
  private final String tsbsTarget;
  private final String notes;
  /** Lab data-dir hints for disk occupancy / compression compare (path case preserved). */
  private final List<String> dataPathsHint;
  private final List<String> compressionAlgorithms;

  public DbCapability(
      String id,
      String displayName,
      String topology,
      List<String> models,
      List<String> scenes,
      boolean transactionsEnabled,
      List<String> isolationLevels,
      boolean ha,
      boolean tsbsFormal,
      boolean tsbsImpl,
      String tsbsTarget,
      String notes) {
    this(
        id,
        displayName,
        topology,
        models,
        scenes,
        transactionsEnabled,
        isolationLevels,
        ha,
        tsbsFormal,
        tsbsImpl,
        tsbsTarget,
        notes,
        Collections.emptyList(),
        Collections.emptyList());
  }

  public DbCapability(
      String id,
      String displayName,
      String topology,
      List<String> models,
      List<String> scenes,
      boolean transactionsEnabled,
      List<String> isolationLevels,
      boolean ha,
      boolean tsbsFormal,
      boolean tsbsImpl,
      String tsbsTarget,
      String notes,
      List<String> dataPathsHint,
      List<String> compressionAlgorithms) {
    this.id = id;
    this.displayName = displayName;
    this.topology = topology;
    this.models = immutableLower(models);
    this.scenes = immutableLower(scenes);
    this.transactionsEnabled = transactionsEnabled;
    this.isolationLevels = immutableLower(isolationLevels);
    this.ha = ha;
    this.tsbsFormal = tsbsFormal;
    this.tsbsImpl = tsbsImpl;
    this.tsbsTarget = tsbsTarget == null ? "" : tsbsTarget;
    this.notes = notes == null ? "" : notes;
    this.dataPathsHint = immutablePreserve(dataPathsHint);
    this.compressionAlgorithms = immutablePreserve(compressionAlgorithms);
  }

  private static List<String> immutableLower(List<String> in) {
    if (in == null || in.isEmpty()) {
      return Collections.emptyList();
    }
    List<String> copy = new ArrayList<String>();
    for (String s : in) {
      if (s != null) {
        copy.add(s.toLowerCase(Locale.ROOT));
      }
    }
    return Collections.unmodifiableList(copy);
  }

  private static List<String> immutablePreserve(List<String> in) {
    if (in == null || in.isEmpty()) {
      return Collections.emptyList();
    }
    List<String> copy = new ArrayList<String>();
    for (String s : in) {
      if (s != null && !s.trim().isEmpty()) {
        copy.add(s.trim());
      }
    }
    return Collections.unmodifiableList(copy);
  }

  public String getId() {
    return id;
  }

  public String getDisplayName() {
    return displayName;
  }

  public String getTopology() {
    return topology;
  }

  public List<String> getModels() {
    return models;
  }

  public List<String> getScenes() {
    return scenes;
  }

  public boolean isTransactionsEnabled() {
    return transactionsEnabled;
  }

  public List<String> getIsolationLevels() {
    return isolationLevels;
  }

  public boolean isHa() {
    return ha;
  }

  public boolean isTsbsFormal() {
    return tsbsFormal;
  }

  public boolean isTsbsImpl() {
    return tsbsImpl;
  }

  public String getTsbsTarget() {
    return tsbsTarget;
  }

  public String getNotes() {
    return notes;
  }

  public List<String> getDataPathsHint() {
    return dataPathsHint;
  }

  public List<String> getCompressionAlgorithms() {
    return compressionAlgorithms;
  }

  public boolean isDistributed() {
    return "distributed".equals(topology);
  }

  public boolean hasModel(String model) {
    return models.contains(model == null ? "" : model.toLowerCase(Locale.ROOT));
  }
}
