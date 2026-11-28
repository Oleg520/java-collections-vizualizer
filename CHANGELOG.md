# Changelog

## Unreleased

- Standardize application CI on the persistent DevPort runner, separate container
  verification from routine Verify, and gate immutable release artifacts on a
  successful owner Verify of the exact current main revision.
- Replace automated browser checks with retained Java/API/Vitest regressions,
  focused local playback and split tests, and documented manual UI acceptance.
