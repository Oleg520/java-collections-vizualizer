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
| Local validation and handoff | DONE |

Backend discovery owns listing and execution. Scenario commands run under the
session lock with their own RESET constructor and preserve physical ID progression.
Unexpected execution failures invalidate the session. The approved follow-up
retains complete public traces and removes the private runtime and navigation.
Test fixtures are independent except for the semantic bucket-lifecycle lesson and
the dynamic product/packaging tests. Localization examples use explicit engine commands.

**Checks:** `./mvnw -B clean verify` passed (24 core, 106 backend, and 1 packaged
JAR test). `npm --prefix frontend run build`, `npm --prefix frontend test`
(137 tests), changed-file Prettier, `python3 -m unittest discover -s scripts/tests -v`
(33 tests), `git diff --check` and OpenAPI schema/reference checks passed.
A separate Maven Verify passed with one extra ArrayList YAML, an explicit RESET
inside its command list, and a temporary order and title edit in HashMap.
The probe and edits were restored before the clean build.

The final independent review found a shared client creation-rate limit in
`PublicScenarioApiTest`. With 64 valid definitions (46 temporary files), the
original contract returned HTTP 429 after 30 creations. With a creation budget
set only on that test context, `./mvnw -B clean verify` passed all 64 cases and
the packaged JAR test. The temporary files were removed.

See [architecture](../ARCHITECTURE.md#каталог-сценариев-60), [authoring](../SCENARIOS.md)
and [regressions](../TESTING.md#автоматические-регрессии). The workflow result for the
current merge candidate is available in the [PR checks](https://github.com/Oleg520/java-collections-vizualizer/pull/93/checks).

**Next action:** Review the scenario simplification in PR #93.
