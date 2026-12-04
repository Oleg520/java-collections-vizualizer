# Issue #60 — Backend-owned YAML scenarios

[Issue #60](https://github.com/Oleg520/java-collections-vizualizer/issues/60)
and [PR #93](https://github.com/Oleg520/java-collections-vizualizer/pull/93).
Branch `feat/60-yaml-scenarios`, base `3219c9425d2c7cea5b06ebd8284e724b69e0a3fc`.
This document's commit is the checkpoint head. The follow-up started from
`d3759cfc7d8f548e68d2a44c5b59e508463d775f` after visual acceptance.

| Phase | Status |
| --- | --- |
| Migrate public YAML, typed execution and RU/EN API | DONE `5066513`, `6b2f6b9` |
| Record pre-migration equivalence | DONE [baseline and CI](../verification/scenarios/baseline.md) |
| Remove manual split runtime and retire the fingerprint gate | DONE |
| Isolate mechanism tests and retain structural split regressions | DONE |
| Public scenario and packaged JAR contracts | DONE |
| Publish follow-up and verify exact candidate | IN PROGRESS |

Backend discovery owns listing and execution. Scenario commands run under the
session lock with their own RESET constructor and preserve physical ID progression.
Unexpected execution failures invalidate the session. The approved follow-up
retains complete public traces and removes the private runtime and navigation.
Test fixtures are independent except for the semantic bucket-lifecycle lesson and
the dynamic product/packaging tests. Localization examples use explicit engine commands.

**Checks:** `./mvnw -B clean verify` and `npm --prefix frontend test` passed during
the follow-up. The current PR run and final clean build are pending.
See [architecture](../ARCHITECTURE.md#каталог-сценариев-60), [authoring](../SCENARIOS.md)
and [automated regressions](../TESTING.md#автоматические-регрессии).

**Next action:** Finish the YAML-only expansion check, then publish the same PR
and verify the exact merge candidate.
