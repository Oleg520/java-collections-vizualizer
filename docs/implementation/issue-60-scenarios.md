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
| YAML loader and immutable catalog | IN PROGRESS |
| Execution and failure policy | TODO |
| Built-in migration | TODO |
| Local split and isolation | TODO |
| Frontend localization and replay | TODO |
| Regressions, docs, visual review and PR | TODO |

Checks: `git fetch origin main` confirmed the base. Java 21 `./mvnw -B clean verify`
passed before migration, including original scenario tests and 144 golden fingerprints.
Measured both original dev fixtures (see baseline). Frontend checks NOT RUN.

**Next action:** Implement the framework-independent executor and the strict YAML
catalog, then switch the API and migrate the 18 built-ins.
