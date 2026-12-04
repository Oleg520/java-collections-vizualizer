# Issue #60 — Backend-owned YAML scenarios

[GitHub issue](https://github.com/Oleg520/java-collections-vizualizer/issues/60).
Branch `feat/60-yaml-scenarios`; reviewed base and initial HEAD
`3219c9425d2c7cea5b06ebd8284e724b69e0a3fc`. Checkpoint HEAD is the commit
containing this document. The original checkout has unrelated local files.

Backend bundles and validates one YAML per scenario, then uses the same immutable
catalog for browsing and execution. Core owns typed commands, trace composition and
physical identity. Preserve routes, trace protocols, session admission/revision and
the session's RESET constructor. Dev fixtures require an explicit local resource
path and activation and are excluded from release packaging.

| Phase | Status |
| --- | --- |
| Baseline and contracts | DONE `032ae2a` ([baseline](../verification/scenarios/baseline.md)) |
| YAML loader and immutable catalog | DONE `57e511b` |
| Execution and failure policy | DONE `5066513` |
| Built-in migration | DONE `5066513` |
| Local split and isolation | DONE `6b2f6b9` |
| Frontend localization and replay | DONE `6b2f6b9` |
| Authoring, API and verification docs | DONE ([authoring](../SCENARIOS.md), [testing](../TESTING.md))
| Final checks, visual review and PR | IN PROGRESS |

Checks: `git fetch origin main` confirmed the base. Java 21 `./mvnw -B clean verify`
passed before migration, including original scenario tests and 144 golden fingerprints.
Measured both original dev fixtures (see baseline).

Catalog, API and execution checkpoint: 10 core and 51 backend tests passed via
`./mvnw -B -pl backend -am -Dtest=ScenarioBaselineTest,ScenarioCatalogTest,HashMapScenarioBehaviorTest,ArrayListScenarioBehaviorTest,ArrayListApiTest,CompactTraceRegistryTest,LocalizationEventContractTest,HashMapEngineTest,SessionStoreTest -Dsurefire.failIfNoSpecifiedTests=false test`.
All 144 golden fingerprints matched. The loader pools equal HashMap string key
literals within each definition to preserve the Java reference-comparison event.
Validated scenarios run in the current engine under its session lock. Exceptions
after execution starts remove the session before the lock is released.

Local split and frontend checkpoint: `./mvnw -B clean verify` passed (94 backend
unit/API tests plus packaged JAR test). `ScenarioJarIT` launched the release JAR,
listed 18 built-ins and verified rejection of both disabled IDs even with the
local profile active. Vitest passed (137 tests), including legacy catalog strings
and event-driven focus. Live preview is available at http://127.0.0.1:5173/.
Manual desktop/mobile visual approval and exact-head GitHub Verify are pending.

Startup tests also prove that adding a valid resource is enough to register a
scenario and that invalid YAML fails Spring startup. Local checks for the final
candidate, manual desktop/mobile approval, PR creation and exact-head GitHub
Verify are pending. The pull request must target `main` and include `Closes #60`.

**Next action:** Run the local validation commands from
[TESTING.md](../TESTING.md), then present the exact candidate preview for visual
approval and publish the single PR when approved.
