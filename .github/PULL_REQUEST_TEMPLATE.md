## Related Issue

Closes #<!-- Required: PRs without an existing GitHub issue will be automatically rejected -->

## Summary

<!-- Explain clearly and in detail what changed, why it changed, and which subsystems/files are affected -->

-

## How to Use

<!-- If you added a new feature, setting, command, or API, explain step-by-step how to use or configure it. Write N/A for pure bug fixes or refactors. -->

-

## Verification

- [ ] Synced base branch with latest upstream/origin before branching
- [ ] `./gradlew build` passes (`apiCheck`, `addonApiCheck`, wired suites)
- [ ] `./gradlew --init-script .github/ci/unwired-tests.init.gradle runUnwiredTests` passes
- [ ] `mc-runtime-test` headless client boot passes in CI
- [ ] If `mchorse.bbs_mod.api` changed: `./gradlew apiDump` updated `api/bbs-api.txt`
- [ ] Tested in-game / `./gradlew runProdClient` (if rendering, UI, or physics changed)

## Checklist

- [ ] Linked to an existing GitHub issue
- [ ] Follows `CONTRIBUTING.md` style (Allman braces, `this.`, `/* */` comments, < 150 LOC methods)
- [ ] No private files, credentials, or local paths included
