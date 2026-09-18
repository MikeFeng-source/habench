# Releasing habench

## Version

Maven version is in `pom.xml` (`0.1.0-SNAPSHOT` until a cut). Tag releases as
`vMAJOR.MINOR.PATCH` (example: `v0.1.0`).

## Checklist

1. `./scripts/ci-gate.sh` is green locally (or CI on the release branch).
2. Update `docs/CHANGE-LOG.md` with user-facing notes for the tag.
3. Confirm licensing statement in `docs/LICENSING.md` / `NOTICE` still matches
   what you ship (Apache 2.0 platform + GPLv2 TPC-C driver components).
4. Create and push an annotated tag:

```bash
git tag -a v0.1.0 -m "habench v0.1.0"
git push <remote> v0.1.0
```

5. GitHub Actions workflow [`.github/workflows/release.yml`](../.github/workflows/release.yml)
   builds the package and attaches `habench.jar` (+ `lib/` zip) to a GitHub
   Release when the tag is pushed (requires a GitHub remote with Actions enabled).

## Gitee

If the primary remote is Gitee only, create the release manually from the same
tag and upload `target/habench.jar` plus `target/lib/` after `./scripts/build.sh`.

## Stars / discoverability

Repository popularity (★) is not controlled by release artifacts. Prefer a clear
README, Topics (`jdbc`, `ha`, `benchmark`, `chaos`), and a first tagged Release
so clones have a downloadable build.
