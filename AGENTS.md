# Working in Java Collections Visualizer

Read [CONTRIBUTING.md](CONTRIBUTING.md), [README.md](README.md), and the relevant [architecture](docs/ARCHITECTURE.md), [testing](docs/TESTING.md) and [CI/CD](docs/CI_CD.md) sections before editing. Work from current main in a focused branch, preserve existing user changes, and follow the approved issue scope. Use English GitHub titles, descriptions, branches and commits. Verify the exact candidate before independent review.

## Documentation and evidence

Keep current product screenshots, operating instructions, licenses and active
contracts in Git. Store historical reports, superseded images, raw measurements
and temporary diagnostics in a private directory outside the checkout. Verify
archived files against a checksum manifest before removing tracked originals.
Use explicit external output paths for profiling tools and check internal links.

## Release preparation

Record meaningful release-impacting changes in `CHANGELOG.md` under `Unreleased` before final review. When a PR completes the agreed release scope, agree the version with the owner before final review and prepare the versioned changelog in that same PR, moving all included entries from `Unreleased` and leaving it available for subsequent changes. A separate changelog-only follow-up PR is exceptional, not routine. A prepared changelog is not evidence of a successful build or deployment. Merge, tag/build and production deployment require their existing separate explicit authorizations.

See [CONTRIBUTING.md](CONTRIBUTING.md#changelog-and-release-preparation) and the release process in [CI/CD](docs/CI_CD.md). Do not change production or infrastructure without explicit authorization.
