# Changelog

## Unreleased

- Standardize application CI on the persistent DevPort runner, separate container
  verification from routine Verify, and gate immutable release artifacts on a
  successful owner Verify of the exact current main revision.
- Replace automated browser checks with retained Java/API/Vitest regressions,
  focused local playback and split tests, and documented manual UI acceptance.
- Remove IntelliJ-based Java formatting from Maven and CI; retain changed-file
  frontend Prettier checks and document local formatting commands.
- Use the provisioned JDK 21 on the persistent runner and keep Docker smoke
  resource ownership labels separate from image metadata.
- Revalidate current remote release tags before building and uploading artifacts.
