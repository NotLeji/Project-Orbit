## Summary

- What changed and why:

## Verification

- [ ] `./gradlew build` passes (`apiCheck`, `addonApiCheck`, 14 wired suites)
- [ ] `./gradlew --init-script .github/ci/unwired-tests.init.gradle runUnwiredTests` passes (18 standalone suites)
- [ ] `mc-runtime-test` headless client boot passes in CI
- [ ] If `mchorse.bbs_mod.api` changed: `./gradlew apiDump` updated `api/bbs-api.txt`
- [ ] Tested in-game / `./gradlew runProdClient` (if rendering, UI, or physics changed)

## Checklist

- [ ] Follows `CONTRIBUTING.md` style (Allman braces, `this.`, `/* */` comments, < 150 LOC methods)
- [ ] No private files, credentials, or local paths included
