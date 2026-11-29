# Verified Java runtime image

This packages the exact JAR already tested by application CI. It never runs Maven,
builds frontend assets, deploys, or accesses private infrastructure. Frontend remains
a separate static artifact. Runtime is pinned Temurin JRE 21 on Ubuntu Noble,
linux/amd64, user 10001:10001, immutable `/app/backend.jar`, API 8080 by default.
Actuator stays on container **loopback** 18083; do not publish it. No database,
application data volume, Node runtime or certificate-writing entrypoint is needed.

## Local check

Use a local Linux Docker daemon and build/test Java first with JDK 21:

```bash
./mvnw clean verify
python3 scripts/package-image.py --jar "$(sh scripts/backend-jar.sh)" \
  --revision "$(git rev-parse HEAD)" --verify-only
```

An untagged build must contain that SHA in its snapshot version. The separate
manual Verify image accepts the exact tagged or untagged JAR with --verify-only,
without publishing a bundle. For a tagged release, provide `--manifest release-bundle/release.json` and the already-packaged
`release-bundle/backend.jar`; the original manifest must match bytes/source/version.
Output must not already exist. A temporary Docker context contains only Dockerfile
and JAR. There is no independent second Java build. No tag or Release is created.

The real-image smoke creates only a uniquely named disposable container/network.
It checks actual JAR digest, revision/version, loopback publishing, non-root,
read-only/no mounts, no-new-privileges, capabilities/seccomp, JVM memory/CPU/process
budgets, trusted proxy differentiation, forged-header quota rejection, management
isolation and SIGTERM. Where the daemon supports AppArmor, docker-default enforce
is checked; Docker Desktop cannot substitute for a production AppArmor acceptance.
These tests create sessions only in their own disposable backend.

## Artifact contract

An owner runs **Build release** on the full `refs/tags/X.Y.Z` ref. The selected
tag supplies the version for the tested JAR, frontend marker and image metadata.
Each successful attempt publishes two ZIPs retained for 90 days.
`release-SHA-ATTEMPT` contains exactly `backend.jar`, `frontend.tar` and
`release.json` with schema 1. `backend-image-SHA-ATTEMPT` contains exactly:

- `image.tar.gz`: docker-save bytes compressed with deterministic gzip timestamp.
- `image.json`: schema 1, repository, full `sha`, JAR build `version`,
  `jar_sha256`, `platform=linux/amd64`, pinned `base_image`, `image_tag`,
  `config_digest`, diagnostic `producer_image_id`, archive size/SHA-256,
  exact `bundle_manifest_sha256`, and `build` run_id/attempt/event.

`config_digest` hashes the actual config bytes in docker-save, not a potentially
store-specific `docker inspect .Id`. Both classic and OCI-backed stores are
supported. After loading, record the target-local ID and require the running
container to use it; verify config/source/JAR binding as well as the archive digest.
Base defaults (including its maintainer labels) are not application provenance.

Consumers verify both GitHub ZIP digests and bind the pair to the same
successful trusted repository, workflow, owner dispatch, run, attempt and SHA.
For tag builds, the direct run response must have the exact `display_title`
`Build release refs/tags/X.Y.Z`. Consumers also resolve the exact tag, verify
main ancestry, match the image metadata to the original bundle manifest and
JAR, and recheck provenance before privileged activation.

Retained main-dispatched builds remain eligible with the SHA-only names
`release-SHA` and `backend-image-SHA`. The tag-title check applies only to tag
builds. For legacy reruns, both ZIPs must have been created after the selected
attempt started and the image metadata must bind that attempt to the bundle.

Repeat builds are allowed. Automatic selection ranks eligible successful runs
by run number and attempt. An explicit `build_run_id` pins its current attempt.
A rerun is eligible when both archives belong to that attempt. Automatic
selection may skip a clearly missing or expired pair. Mixed or ambiguous
attempt evidence, corrupt bytes or drift during verification stop selection
without fallback. Use a new dispatch when an earlier build must stay
independently selectable. Rollback follows retained deployment receipts.
[Release and recovery contract](https://github.com/Oleg520/infra/blob/ec51401b627c364a4d970b7f0c8952f9514b121f/docs/tag-release-migration.md#minimal-consumer-contract)

Verify image exercises the same platform-specific Docker save and config identity
without publishing a release artifact; routine PR Verify does not build images. Keep original current/previous bundles, images and metadata
beyond Actions' 90-day retention; never rebuild on the target or deploy `latest`.
Future image rebuilds/base updates are separately reviewed immutable artifacts.

Runtime policy and delivery/recovery belong to the operator. A single-instance
restart loses in-memory sessions; health status is not automatic rollback.
An image does not make frontend/backend switching atomic. Preserve previous
hashed frontend assets and compatibility with old tabs during updates/recovery.

## Release identity before first activation

An operator must explicitly select the first eligible version after review.
A technical patch is safe only if the
source diff from the last product release contains packaging/operations changes
and no unshipped product scope. Otherwise stop and agree a truthful version or a
separately verified source-artifact handoff. Do not silently retag an existing SHA
or label unreleased product features as a packaging-only patch.
