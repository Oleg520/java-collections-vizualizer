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
| Baseline and contracts | DONE ([baseline](../verification/scenarios/baseline.md)) |
| YAML loader and immutable catalog | DONE |
| Execution and failure policy | DONE |
| Built-in migration | DONE |
| Local split and isolation | IN PROGRESS |
| Frontend localization and replay | IN PROGRESS |
| Regressions, docs, visual review and PR | TODO |

Checks: `git fetch origin main` confirmed the base. Java 21 `./mvnw -B clean verify`
passed before migration, including original scenario tests and 144 golden fingerprints.
Measured both original dev fixtures (see baseline). Frontend checks NOT RUN.

Catalog, API and execution checkpoint: 10 core and 51 backend tests passed via
`./mvnw -B -pl backend -am -Dtest=ScenarioBaselineTest,ScenarioCatalogTest,HashMapScenarioBehaviorTest,ArrayListScenarioBehaviorTest,ArrayListApiTest,CompactTraceRegistryTest,LocalizationEventContractTest,HashMapEngineTest,SessionStoreTest -Dsurefire.failIfNoSpecifiedTests=false test`.
All 144 golden fingerprints matched. The loader pools equal HashMap string key
literals within each definition to preserve the Java reference-comparison event.
Validated scenarios run in the current engine under its session lock. Exceptions
after execution starts remove the session before the lock is released.

**Next action:** Wire catalog metadata and focused playback into React, then verify
dev HTTP behavior and packaged JAR isolation.
