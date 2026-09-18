# Contributing to habench

## Identity

This repository is **habench** (`com.github.habench:habench`).
Please use that name in docs, issues, and commit messages. Do not describe
habench as a BenchmarkSQL fork, rebrand, or revision.

## Licensing for contributors

- By default, contributions are accepted under the **Apache License 2.0**
  (match existing file headers).
- Do not remove copyright notices when touching heritage TPC-C driver code.
- Public licensing statement: [LICENSING.md](LICENSING.md).

## Commit messages

Prefer [Conventional Commits](https://www.conventionalcommits.org/)-style
subjects so history stays searchable.

**Do not rewrite published history** to clean up old bare `fix` / `update`
commits. Those remain in git history; new commits must follow the rules below.

### Format

```
<type>(optional-scope): <imperative summary>

Optional body: why the change was needed.
```

Allowed types: `feat`, `fix`, `docs`, `test`, `build`, `refactor`, `chore`,
`perf`, `ci`, `style`.

The summary after `: ` must be meaningful (at least ~8 characters). Prefer a
scope when it helps (`verify`, `chaos`, `ui`, `tsbs`, …).

### Good examples

```
feat(verify): add insert-HA row accounting checks
fix(chaos): destroy multi-uid ChaosBlade experiments
test(orchestrator): cover ConsistencyVerifier legacy path
build: require Java 11 and run npm during package
docs: document single-command build via scripts/build.sh
```

### Rejected subjects

Do **not** use subjects that are only:

```
fix
update
wip
tmp
misc
changes
```

or any equally vague one-word message. Squash-merge PR titles should also be
Conventional Commits–style when the host supports rewriting the merge commit.

### Optional local hook

To enforce the rules on this clone only:

```bash
./scripts/install-githooks.sh
```

This sets `core.hooksPath` to `scripts/githooks/` (`commit-msg`). It does not
scan or rewrite existing history. Merge and revert commits are allowed.

## Tests

```bash
mvn -Dskip.ui=true test
```

Add or extend unit tests under `src/test/java` for verify, chaos catalog, YAML
loading, and other pure logic. Prefer tests that do not require a live database.

### Vendor config smoke (L0, default `mvn test`)

- `SysbenchVendorHaSmokeTest` — OceanBase / TiDB / KaiwuDB HA YAML
  (`src/test/resources/fixtures/sysbench-ha/`)
- `TpccVendorHaSmokeTest` — OceanBase / TiDB / KaiwuDB TPC-C HA YAML
  (`src/test/resources/fixtures/tpcc-ha/`)
- `TsbsVendorSmokeTest` — KaiwuDB / TDengine TSBS connection YAML
  (`src/test/resources/fixtures/tsbs/`)

No live cluster required.

```bash
mvn -Dskip.ui=true \
  -Dtest=SysbenchVendorHaSmokeTest,TpccVendorHaSmokeTest,TsbsVendorSmokeTest \
  test
./scripts/smoke-experiment.sh --l0-only

# Preferred CI gate (RPO/accounting unit tests + L0 + node.env check + package)
./scripts/ci-gate.sh
```

### Integration smoke (optional L1)

End-to-end path: YAML → `ExperimentOrchestrator` → real JDBC (Sysbench, TPC-C,
TSBS/`postgresql`) → `chaos.mode: noop` → `COMPLETED`.

```bash
# Docker (Testcontainers) or external PG via SMOKE_JDBC_URL
./scripts/smoke-experiment.sh
# or
mvn -Dskip.ui=true -Psmoke verify
```

Default `mvn test` / `mvn package` **skips** `*IT.java` (`skipITs=true`). Without
Docker and without `SMOKE_JDBC_URL`, the smoke IT is skipped rather than failed.

## Build

```bash
./scripts/build.sh
# or: mvn package
```

See [BUILDING.md](BUILDING.md). After packaging, restart `runUIServer.sh`.

## Code style

The code is formatted with Google Java code style:
[https://google.github.io/styleguide/javaguide.html](https://google.github.io/styleguide/javaguide.html)

If you use Eclipse IDE, import:
[https://github.com/google/styleguide/blob/gh-pages/eclipse-java-google-style.xml](https://github.com/google/styleguide/blob/gh-pages/eclipse-java-google-style.xml)

    Preferences > Java > Code style > Formatter > Active profile > Import

Format:

    Right click on src/main/java > Source > Format

Or in the editor: `Ctrl+Shift+F` / `Cmd+Shift+F`.

## Documentation

- Keep [README.md](../README.md), [ARCHITECTURE.md](ARCHITECTURE.md), and
  [BUILDING.md](BUILDING.md) aligned with the actual entry points and UI
  (Jetty + React, not Flask).
- New public behavior should be reflected in `ARCHITECTURE.md` when it changes
  experiment lifecycle, chaos modes, or driver contracts.
- License headers for new Java files: Apache License 2.0 (match existing files).
- Licensing / TPC-C driver heritage notes: [LICENSING.md](LICENSING.md).
