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

The [private release build](../docs/CI_CD.md#выпуск) uses the same tested JAR
for the image and `release.zip`. The accompanying `image.zip` contains two files.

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

Follow the [release artifact contract](../docs/RELEASE_ARTIFACTS.md#verification-and-retention)
to verify and retain the archive pair. Match the image metadata against the
original `release.json` bytes and JAR before activation.
