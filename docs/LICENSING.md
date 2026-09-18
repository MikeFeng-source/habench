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
| TPC-C driver | Some in-process TPC-C driver code was historically published under **GPLv2** |
| habench platform work | Experiment orchestration, Sysbench/TSBS drivers, chaos, verify, Jetty+React UI, and related docs — contributed under **Apache 2.0** |

## What Apache 2.0 covers here

The project’s `LICENSE` file is Apache License 2.0. New and habench-authored
files use Apache 2.0 headers (see existing Java sources). Contributions are
expected under the same terms unless a contribution agreement says otherwise
(see [CONTRIBUTING.md](CONTRIBUTING.md)).

## TPC-C driver (GPLv2)

habench keeps an in-process TPC-C `LoadDriver` that includes historical code
published under the GNU General Public License, version 2. Original authors and
contributors retain copyright in their respective contributions. Attribution
and history pointers:

- [NOTICE](../NOTICE)
- [CHANGE-LOG.md](CHANGE-LOG.md)
- Git history of this repository

This document **does not** claim that those authors have relicensed their
work to Apache 2.0, or that every historical file is free of GPLv2 obligations
in every redistribution scenario.

## Commercial / proprietary packaging

**Apache-2.0 alone does not clear combining this distribution with closed-source
products.** The shippable tree includes in-process TPC-C driver code with
**GPLv2** history. If you:

- redistribute binaries that include that TPC-C driver together with proprietary
  code, or
- statically/dynamically link proprietary modules into the same deliverable as
  that driver,

you must obtain your own legal assessment of GPLv2 obligations (derivative work,
source offer, license compatibility). This project does **not** provide a
commercial exception or dual-license grant for the TPC-C driver.

Practical options to discuss with counsel:

1. Ship habench **as-is** under the notices in `LICENSE` + `NOTICE` (open use).
2. Exclude or replace the TPC-C driver and ship only Apache-2.0-covered drivers
   (Sysbench / TSBS) if that meets your workload needs.
3. Negotiate a separate license with copyright holders of the GPLv2 TPC-C code
   before proprietary bundling — not something this repository can grant.

## Practical guidance for users and redistributors

1. **Using habench as-is** (run experiments, UI, reports): follow
   `LICENSE` + `NOTICE`; keep NOTICE with redistributed binaries when required
   by Apache 2.0.
2. **Combining with proprietary products**: see **Commercial / proprietary
   packaging** above — do not treat the Apache-2.0 `LICENSE` file as a complete
   clearance for closed-source bundling.
3. **Porting large chunks of TPC-C driver code**: keep provenance clear in
   commit messages / PR description; do not strip copyright notices.
4. **Trademarks**: TPC-C is a trademark of the TPC. This software is not an
   official TPC benchmark (see `NOTICE`).

## What we are not doing

- Rewriting git history to erase GPLv2-era commits
- Claiming a completed relicensing without a documented agreement
- Using this page as a substitute for counsel review on commercial redistribution

## Related files

| File | Role |
|------|------|
| [LICENSE](../LICENSE) | Apache License 2.0 text |
| [NOTICE](../NOTICE) | Copyright and attribution |
| [docs/LICENSE.txt](LICENSE.txt) | Copy packaged with docs site |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Contribution and commit norms |
