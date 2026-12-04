# Scenario migration evidence

The migration compared 144 SHA-256 fingerprints of complete traces for all 18
original scenarios before and after the backend YAML change. The cases covered
representative session constructors, fresh and previously used engines, subsequent
ordinary RESET and the first subsequent insertion.

- [Pre-migration baseline commit `032ae2a`](https://github.com/Oleg520/java-collections-vizualizer/commit/032ae2a0b63255097bcf5c31d3482407c34b990f)
- [Reviewed migration head `d3759cf`](https://github.com/Oleg520/java-collections-vizualizer/commit/d3759cfc7d8f548e68d2a44c5b59e508463d775f)
- [Passing Verify 47309587344](https://github.com/Oleg520/java-collections-vizualizer/actions/runs/47309587344)

The owner-approved follow-up removed the fingerprint fixture and test after this
comparison. Routine verification now discovers every public YAML and checks the
API contract, with independent engine, codec and session regressions.
See [TESTING.md](../../TESTING.md).
