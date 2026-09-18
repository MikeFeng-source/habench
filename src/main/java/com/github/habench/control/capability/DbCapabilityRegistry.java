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

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.yaml.snakeyaml.Yaml;

/**
 * Loads {@code config/db-capabilities.yaml} and enforces matrix hard constraints:
 * HA = distributed only; formal TSBS = timeseries only; transaction/Jepsen = relational
 * only; consistency (RPO accounting) and stability = all databases.
 */
public final class DbCapabilityRegistry {
  private static final Logger log = LogManager.getLogger(DbCapabilityRegistry.class);
  private static final Object LOCK = new Object();
  private static DbCapabilityRegistry instance;

  private final Map<String, DbCapability> databases;
  private final Map<String, String> aliases;
  private final Map<String, List<String>> sceneRequiredModels;
  private final List<String> policySummary;

  private DbCapabilityRegistry(
      Map<String, DbCapability> databases,
      Map<String, String> aliases,
      Map<String, List<String>> sceneRequiredModels,
      List<String> policySummary) {
    this.databases = databases;
    this.aliases = aliases;
    this.sceneRequiredModels = sceneRequiredModels;
    this.policySummary = policySummary;
  }

  public static DbCapabilityRegistry get() {
    synchronized (LOCK) {
      if (instance == null) {
        instance = load();
      }
      return instance;
    }
  }

  /** Test helper. */
  static void resetForTests() {
    synchronized (LOCK) {
      instance = null;
    }
  }

  public static DbCapabilityRegistry load() {
    Exception last = null;
    for (Path candidate : candidatePaths()) {
      if (candidate != null && Files.isRegularFile(candidate)) {
        try {
          try (Reader reader =
              Files.newBufferedReader(candidate, StandardCharsets.UTF_8)) {
            return parse(reader);
          }
        } catch (Exception e) {
          last = e;
          log.warn("Failed loading db-capabilities from {}: {}", candidate, e.toString());
        }
      }
    }
    InputStream in =
        DbCapabilityRegistry.class.getResourceAsStream("/config/db-capabilities.yaml");
    if (in != null) {
      try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
        return parse(reader);
      } catch (Exception e) {
        last = e;
      }
    }
    throw new IllegalStateException(
        "Unable to load config/db-capabilities.yaml"
            + (last == null ? "" : (": " + last.getMessage())),
        last);
  }

  private static List<Path> candidatePaths() {
    List<Path> out = new ArrayList<Path>();
    String env = System.getenv("HAB_DB_CAPABILITIES");
    if (env != null && !env.trim().isEmpty()) {
      out.add(Paths.get(env.trim()));
    }
    String prop = System.getProperty("habench.dbCapabilities");
    if (prop != null && !prop.trim().isEmpty()) {
      out.add(Paths.get(prop.trim()));
    }
    Path cwd = Paths.get("").toAbsolutePath().normalize();
    out.add(cwd.resolve("config/db-capabilities.yaml"));
    out.add(cwd.resolve("../config/db-capabilities.yaml"));
    out.add(cwd.resolve("../../config/db-capabilities.yaml"));
    // target/run → repo root
    out.add(cwd.resolve("../../config/db-capabilities.yaml").normalize());
    return out;
  }

  @SuppressWarnings("unchecked")
  static DbCapabilityRegistry parse(Reader reader) {
    Yaml yaml = new Yaml();
    Map<String, Object> root = (Map<String, Object>) yaml.load(reader);
    if (root == null) {
      throw new IllegalArgumentException("empty db-capabilities.yaml");
    }

    Map<String, String> aliases = new LinkedHashMap<String, String>();
    Object aliasesObj = root.get("aliases");
    if (aliasesObj instanceof Map) {
      for (Map.Entry<?, ?> e : ((Map<?, ?>) aliasesObj).entrySet()) {
        if (e.getKey() != null && e.getValue() != null) {
          aliases.put(
              e.getKey().toString().toLowerCase(Locale.ROOT),
              e.getValue().toString().toLowerCase(Locale.ROOT));
        }
      }
    }

    Map<String, List<String>> sceneRequiredModels = new LinkedHashMap<String, List<String>>();
    Object sceneRulesObj = root.get("scene_rules");
    if (sceneRulesObj instanceof Map) {
      for (Map.Entry<?, ?> e : ((Map<?, ?>) sceneRulesObj).entrySet()) {
        if (!(e.getValue() instanceof Map)) {
          continue;
        }
        Map<?, ?> rule = (Map<?, ?>) e.getValue();
        sceneRequiredModels.put(
            e.getKey().toString().toLowerCase(Locale.ROOT),
            stringList(rule.get("requires_models")));
      }
    }

    List<String> policySummary = new ArrayList<String>();
    Object policyObj = root.get("policy");
    if (policyObj instanceof Map) {
      Object summary = ((Map<?, ?>) policyObj).get("summary");
      if (summary instanceof List) {
        for (Object o : (List<?>) summary) {
          if (o != null) {
            policySummary.add(o.toString());
          }
        }
      }
    }

    Map<String, DbCapability> databases = new LinkedHashMap<String, DbCapability>();
    Object dbsObj = root.get("databases");
    if (!(dbsObj instanceof Map)) {
      throw new IllegalArgumentException("databases: section required");
    }
    for (Map.Entry<?, ?> e : ((Map<?, ?>) dbsObj).entrySet()) {
      String id = e.getKey().toString().toLowerCase(Locale.ROOT);
      if (!(e.getValue() instanceof Map)) {
        continue;
      }
      Map<?, ?> entry = (Map<?, ?>) e.getValue();
      Map<?, ?> tx =
          entry.get("transactions") instanceof Map
              ? (Map<?, ?>) entry.get("transactions")
              : Collections.emptyMap();
      Map<?, ?> disk =
          entry.get("disk_compression") instanceof Map
              ? (Map<?, ?>) entry.get("disk_compression")
              : Collections.emptyMap();
      databases.put(
          id,
          new DbCapability(
              id,
              str(entry.get("display_name"), id),
              str(entry.get("topology"), "").toLowerCase(Locale.ROOT),
              stringList(entry.get("models")),
              stringList(entry.get("scenes")),
              bool(tx.get("enabled"), false),
              stringList(tx.get("isolation_levels")),
              bool(entry.get("ha"), false),
              bool(entry.get("tsbs_formal"), false),
              bool(entry.get("tsbs_impl"), false),
              str(entry.get("tsbs_target"), ""),
              str(entry.get("notes"), ""),
              stringListPreserve(disk.get("data_paths_hint")),
              stringListPreserve(disk.get("algorithms"))));
    }

    return new DbCapabilityRegistry(
        Collections.unmodifiableMap(databases),
        Collections.unmodifiableMap(aliases),
        Collections.unmodifiableMap(sceneRequiredModels),
        Collections.unmodifiableList(policySummary));
  }

  private static String str(Object o, String dflt) {
    return o == null ? dflt : o.toString();
  }

  private static boolean bool(Object o, boolean dflt) {
    if (o == null) {
      return dflt;
    }
    if (o instanceof Boolean) {
      return ((Boolean) o).booleanValue();
    }
    return Boolean.parseBoolean(o.toString());
  }

  private static List<String> stringList(Object o) {
    if (!(o instanceof List)) {
      return Collections.emptyList();
    }
    List<String> out = new ArrayList<String>();
    for (Object x : (List<?>) o) {
      if (x != null) {
        out.add(x.toString().toLowerCase(Locale.ROOT));
      }
    }
    return out;
  }

  /** Paths / algorithm names — preserve case (do not lower-case absolute paths). */
  private static List<String> stringListPreserve(Object o) {
    if (!(o instanceof List)) {
      return Collections.emptyList();
    }
    List<String> out = new ArrayList<String>();
    for (Object x : (List<?>) o) {
      if (x != null && !x.toString().trim().isEmpty()) {
        out.add(x.toString().trim());
      }
    }
    return out;
  }

  public String normalizeId(String raw) {
    if (raw == null) {
      return "";
    }
    String key = raw.trim().toLowerCase(Locale.ROOT);
    String mapped = aliases.get(key);
    return mapped == null ? key : mapped;
  }

  public DbCapability get(String dbId) {
    String key = normalizeId(dbId);
    DbCapability cap = databases.get(key);
    if (cap == null) {
      throw new IllegalArgumentException(
          "unknown databaseId " + dbId + "; known: " + databases.keySet());
    }
    return cap;
  }

  public boolean has(String dbId) {
    return databases.containsKey(normalizeId(dbId));
  }

  public Map<String, DbCapability> databases() {
    return databases;
  }

  public List<String> policySummary() {
    return policySummary;
  }

  /**
   * Validate experiment against registry. Returns human-readable violations (empty if ok).
   *
   * @param allowImplTsbs when true, permit tsbs_impl smoke outside formal matrix
   */
  public List<String> validateExperiment(
      String databaseId, String driverType, boolean haEnabled, boolean allowImplTsbs) {
    List<String> failures = new ArrayList<String>();
    if (databaseId == null || databaseId.trim().isEmpty()) {
      return failures;
    }
    DbCapability cap;
    try {
      cap = get(databaseId);
    } catch (IllegalArgumentException e) {
      failures.add(e.getMessage());
      return failures;
    }

    String scene = driverType == null ? "" : driverType.trim().toLowerCase(Locale.ROOT);
    if (!scene.isEmpty()) {
      List<String> required = sceneRequiredModels.get(scene);
      boolean implTsbsSmoke =
          allowImplTsbs && "tsbs".equals(scene) && cap.isTsbsImpl();
      if (required != null && !required.isEmpty() && !implTsbsSmoke) {
        boolean ok = false;
        for (String m : required) {
          if (cap.hasModel(m)) {
            ok = true;
            break;
          }
        }
        if (!ok) {
          failures.add(
              "database "
                  + cap.getId()
                  + " models="
                  + cap.getModels()
                  + " cannot run scene "
                  + scene
                  + " (requires one of "
                  + required
                  + ")");
        }
      }
      if (!cap.getScenes().contains(scene) && !implTsbsSmoke) {
        failures.add(
            "database "
                + cap.getId()
                + " does not allow scene "
                + scene
                + "; allowed="
                + cap.getScenes());
      }
      if ("tsbs".equals(scene)) {
        if (!cap.isTsbsFormal() && !implTsbsSmoke) {
          failures.add(
              "database "
                  + cap.getId()
                  + " is not in formal TSBS matrix (timeseries products only)."
                  + " Set allowImplTsbs / --allow-impl-tsbs for smoke.");
        }
        if (!cap.isTsbsImpl() && !cap.isTsbsFormal()) {
          failures.add("database " + cap.getId() + " has no TSBS loader");
        }
      }
    }

    if (haEnabled) {
      if (!cap.isHa() || !cap.isDistributed()) {
        failures.add(
            "database "
                + cap.getId()
                + " is not HA-eligible (topology="
                + cap.getTopology()
                + ", ha="
                + cap.isHa()
                + "). Formal HA is distributed only.");
      }
    }
    return failures;
  }

  /** Transaction / Jepsen goal: relational + transactions.enabled. */
  public List<String> validateTransactionGoal(String databaseId) {
    List<String> failures = new ArrayList<String>();
    if (databaseId == null || databaseId.trim().isEmpty()) {
      failures.add("databaseId required for transaction goal");
      return failures;
    }
    DbCapability cap = get(databaseId);
    if (!cap.hasModel("relational")) {
      failures.add(
          "transaction/Jepsen requires relational model; "
              + cap.getId()
              + " models="
              + cap.getModels());
    }
    if (!cap.isTransactionsEnabled()) {
      failures.add(
          "transaction/Jepsen requires transactions.enabled; "
              + cap.getId()
              + " has transactions.enabled=false");
    }
    return failures;
  }
}
