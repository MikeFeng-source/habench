# Licensing

This page is the **public licensing statement** for habench. It does not
replace legal advice. If you redistribute or combine this software with
proprietary code, evaluate obligations for your own use case (and consult
counsel when needed).

## Summary

| Item | Statement |
|------|-----------|
| This repository | Declared under the [Apache License 2.0](../LICENSE) |
| Attribution | See [NOTICE](../NOTICE) |
| TPC-C driver heritage | Some in-process TPC-C driver code was historically published in [BenchmarkSQL](https://github.com/pgsql-io/benchmarksql) under **GPLv2** |
| habench platform work | Experiment orchestration, Sysbench/TSBS drivers, chaos, verify, Jetty+React UI, and related docs — contributed under **Apache 2.0** |

habench is **not** positioned as a BenchmarkSQL fork, rebrand, or successor
product. BenchmarkSQL is mentioned only for provenance of certain TPC-C driver
files.

## What Apache 2.0 covers here

The project’s `LICENSE` file is Apache License 2.0. New and habench-authored
files use Apache 2.0 headers (see existing Java sources). Contributions are
expected under the same terms unless a contribution agreement says otherwise
(see [CONTRIBUTING.md](CONTRIBUTING.md)).

## TPC-C driver heritage (GPLv2)

habench keeps an in-process TPC-C `LoadDriver` that includes historical code
lineage. That lineage was published under the GNU General Public License,
version 2. Original authors and contributors retain copyright in their
respective contributions. Attribution and history pointers:

- [NOTICE](../NOTICE)
- [CHANGE-LOG.md](CHANGE-LOG.md) (heritage sections retained for attribution)
- Git history of this repository

This document **does not** claim that those authors have relicensed their
work to Apache 2.0, or that every historical file is free of GPLv2 obligations
in every redistribution scenario.

## Practical guidance for users and redistributors

1. **Using habench as-is** (run experiments, UI, reports): follow
   `LICENSE` + `NOTICE`; keep NOTICE with redistributed binaries when required
   by Apache 2.0.
2. **Combining with proprietary products**: if your distribution includes
   GPLv2-heritage TPC-C driver code together with closed-source components,
   **you** must assess whether GPLv2 “derivative work” / distribution rules
   apply. This README/docs set cannot decide that for you.
3. **Porting large chunks of heritage TPC-C code**: keep provenance clear in
   commit messages / PR description; do not strip copyright notices.
4. **Trademarks**: TPC-C is a trademark of the TPC. This software is not an
   official TPC benchmark (see `NOTICE`).

## What we are not doing

- Rewriting git history to erase GPLv2-era commits
- Claiming a completed relicensing without a documented agreement
- Using this page as a substitute for counsel review on commercial redistribution
- Presenting habench as a BenchmarkSQL revision or drop-in replacement

## Related files

| File | Role |
|------|------|
| [LICENSE](../LICENSE) | Apache License 2.0 text |
| [NOTICE](../NOTICE) | Copyright and heritage attribution |
| [docs/LICENSE.txt](LICENSE.txt) | Copy packaged with docs site |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Contribution and commit norms |
