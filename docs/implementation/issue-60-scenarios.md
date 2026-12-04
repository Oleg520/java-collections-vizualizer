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
| Final checks, visual review and PR | DONE ([PR #93](https://github.com/Oleg520/java-collections-vizualizer/pull/93)) |

## Verification and handoff

- `git fetch origin main` confirmed the reviewed base. The original
  `./mvnw -B clean verify` and 144 golden fingerprints passed at baseline.
- Final local suites passed with Java 21 and Node 24. Commands were
  `./mvnw -B clean install`, `npm --prefix frontend run build`,
  `npm --prefix frontend test` (137 tests),
  `PR_BASE_SHA=origin/main npm --prefix frontend run format:check`,
  `python3 -m unittest discover -s scripts/tests -v` (33 tests),
  `git diff --check origin/main` and OpenAPI YAML parsing and reference checks.
- `./mvnw -B clean verify` also passed with a temporary YAML-only tenth HashMap
  scenario. The extra file was removed. Original goldens only cover the original
  IDs so new definitions remain a YAML-only change.
- The dev HTTP smoke executed all 20 scenarios with the documented Spring Boot
  launch. All calls succeeded and each advanced the existing session by one
  revision. The production JAR test verified absence and rejection of both local
  IDs even with the local profile requested. The frontend build contains no local
  scenario IDs. [Split measurement](../verification/scenarios/baseline.md).
- The loader shares identical scenario string key literals inside one definition
  to preserve the Java reference-comparison event. Scenario RESET retains
  physical IDs and the session's configured RESET constructor. Execution errors
  invalidate the session before unlocking it.
- The owner approved the local desktop/mobile preview for PR publication.
  The dev preview remains available at http://127.0.0.1:5173/. Local checks
  passed on candidate `1b7db8d567a5906cef0fde11227b14ca1d39f1cf`.
- [PR #93](https://github.com/Oleg520/java-collections-vizualizer/pull/93)
  targets `main` and closes #60. [GitHub Verify](https://github.com/Oleg520/java-collections-vizualizer/actions/runs/47309359586)
  passed for source head `295d3955cc6d7461a4fa824f78b31ec737269c7a`.
  Checkout used the effective merge SHA `2fe377df6096eda5860c9927d34552154b54742b`.
  The final documentation-only checkpoint is tracked in the
  [current PR checks](https://github.com/Oleg520/java-collections-vizualizer/pull/93/checks).

**Next action:** Review the PR. Scenario authoring and operational checks are
documented in [SCENARIOS.md](../SCENARIOS.md) and [TESTING.md](../TESTING.md).

## Owner-approved follow-up

Started from PR head `d3759cfc7d8f548e68d2a44c5b59e508463d775f`.
The [updated issue](https://github.com/Oleg520/java-collections-vizualizer/issues/60)
supersedes the local split UI and permanent baseline fixture requirements.

| Phase | Status |
| --- | --- |
| Remove local split UI and runtime | IN PROGRESS |
| Isolate mechanism tests and retain migration evidence | TODO |
| Public scenario and packaged JAR contracts | TODO |
| Docs and exact-head Verify | TODO |

**Next action:** Remove the dedicated split paths and keep independent split regressions.
