# Contributing

These conventions apply to all future contributions, including work by coding agents.

## Language and naming

- Use English for new branch names, commit subjects and bodies, PR titles and
  descriptions, and issue titles and descriptions.
- Russian documentation and the current Russian UI are allowed. Existing
  documentation does not need translation; UI localization is separate work.
- Use a clear branch prefix and a short English purpose, for example:
  `feat/add-tree-search`, `fix/limit-full-trace`, `docs/contributing-guidelines`,
  or `chore/update-build-tools`.
- Prefer Conventional Commits in English, such as
  `fix: reject full traces before executing commands` or
  `docs: add contribution guidelines`.

## One issue, one branch, one PR

1. Start from an up-to-date `main` and create one dedicated branch for the issue.
   Keep the change focused; unrelated issues belong in separate branches and PRs.
2. Commit and push to that branch. Do not push directly to `main` during normal
   development.
3. Open one PR targeting `main` and link the issue. Use `Closes #123` when the PR
   fully resolves it, or `Refs #123` for a related change that does not close it.
4. Explain the problem, resulting behavior, validation, and any material limitations
   in English. A title such as `Prevent oversized full trace responses` is preferred
   to a generic title such as `Fix bug`.
5. Obtain maintainer review and approval, and wait for successful CI before merge.
   Address review feedback and rerun affected checks after changes. Passing CI
   alone does not replace review. Coding agents must not merge without an explicit
   instruction from the maintainer.

Review and CI are team/process requirements; they do not require paid branch
protection features or changes to repository settings.

## Changelog and release preparation

Record meaningful release-impacting changes in `CHANGELOG.md` under `Unreleased` before final review. When a PR completes the agreed release scope, agree the version with the owner before final review and prepare the versioned changelog in that same PR, moving all included entries from `Unreleased` and leaving it available for subsequent changes. A separate changelog-only follow-up PR is exceptional, not routine. A prepared changelog is not evidence of a successful build or deployment. Merge, tag/build and production deployment require their existing separate explicit authorizations.

Follow the [release runbook](docs/CI_CD.md#выпуск) for the public build and release process.

## Verification

Use the relevant build and test commands in the [testing guide](docs/TESTING.md), and
record the results in the PR. For documentation-only changes, check Markdown,
local links, and `git diff --check`; new application tests are unnecessary.
The existing GitHub Actions checks must still pass before merge.

## Source formatting

Java formatting is the developer's or coding agent's responsibility. Use the
existing Java style and [EditorConfig](.editorconfig) as guidance. Review the
diff and keep unrelated formatting changes out of functional PRs. Neither
Maven nor CI installs an IDE or runs an automatic Java formatter.

Frontend retains Prettier. CI checks changed tracked frontend files against
the PR base; run the same check locally from the repository root:

```bash
npm --prefix frontend ci
npm --prefix frontend run format:check
npm --prefix frontend run format
```

The last command explicitly reformats frontend sources and configuration files.
Review the diff, avoid unrelated reformatting, and use a separate formatting
commit when appropriate. For a targeted fix, use the installed Prettier
(`cd frontend && npx --no-install prettier --write src/path/to/file.tsx`).
See [CI/CD](docs/CI_CD.md) for the verification scope.

## Preserve existing history

Apply these conventions going forward. Do not rewrite existing Git history,
force-push rewritten published commits, or retroactively edit old PRs, issues,
or documentation merely to change their language or naming.

## Java values and defaults

- Give shared rules an owner in the relevant model/component. Collection snapshot
  `SCHEMA_VERSION` values also govern their trace/session envelopes; error schema
  versions and compact wire encoding names have independent lifecycles. Avoid
  generic `Constants` classes and sharing values just because their numbers match.
- Keep request negotiation in `SnapshotProtocol`: `snapshotVersion=0` means
  unspecified, never HashMap V1 support. HashMap requires V2 before reads/writes;
  ArrayList retains its existing acceptance of 0/1/2. Missing/empty encoding selects
  `full`, subject to the full-trace policy; `compact` is a request selector, while
  `node-table-v2` and `array-frames-v1` identify response formats.
- Deployment defaults and environment overrides belong in `application.yml`;
  Java injects and validates them without repeating fallback defaults. Document
  sentinels next to their interpretation (for example, automatic per-client quota).
- Keep OpenJDK algorithm constants separate from collection teaching limits and
  deployment settings. Reuse an existing constant for the same rule, including
  reported bounds; leave routes, local JSON keys, ordinary arithmetic and concrete
  scenario data inline. Preserve independent literal expectations and fixed wire
  fixtures in contract tests so changing a constant cannot silently update the test.

## Dependency licensing

The owner grants the linking permission in licenses/JCV_LINKING_EXCEPTION.txt
for original JCV Java code. The OpenJDK-derived files retain their original
copyright headers, GPL-2.0-only terms and Classpath Exception. Frontend and
other project materials remain GPL-2.0-only. Third-party components retain
their own terms.

When adding or changing a runtime dependency, review its exact license,
copyright, bundled code and NOTICE, corresponding source availability and
compatibility with the linking permission. Record approved coordinates,
version, original binary SHA-256, license choice and source evidence in
licenses/. Update frontend notices and the reviewed lockfile inventory when
changing npm dependencies. Review the pinned image and its Ubuntu and Temurin
source inventories whenever the Dockerfile changes. Check whether license
terms apply to browser delivery, binaries or images. Never remove upstream
notices or add third-party code to an OpenJDK-derived file under an incompatible
license.

The license generator fails when runtime archives, npm versions or integrity,
or the reviewed Dockerfile differ from these inventories. A dependency update
must update the inventory and license materials in the same reviewed change.
An SBOM or a license name alone does not provide corresponding source.
