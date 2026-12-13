# Verified release artifacts

The [private release build](CI_CD.md#выпуск) produces two ZIP archives from
one [tagged JCV commit](VERSIONING.md). Infra stores them privately and
binds their sizes and SHA-256 digests to the successful build attempt.

| Archive | File | Contract |
| --- | --- | --- |
| `release.zip` | `backend.jar` | Tested Spring Boot executable with the tag version in build-info |
| | `frontend.tar` | Static Vite output including `index.html`, `licenses.txt`, assets and a `release.json` marker with the source SHA and version |
| | `release.json` | Schema 1 manifest with repository, full source SHA, version, API origin, sizes and SHA-256 digests of the JAR and TAR |
| `image.zip` | `image.tar.gz` | Verified Linux/amd64 [Java image](../docker/README.md#artifact-contract) containing the same JAR |
| | `image.json` | Image metadata binding the archive to the JAR, original release manifest and build attempt |

## Verification and retention

Before delivery, verify the trusted workflow, run and attempt, tag target and
source commit ancestry on `main`. Check both archive digests and the file
digests in their manifests. Match the JAR version, frontend marker, API origin
and image metadata to the selected release. Reject mixed attempts, unsafe
paths, duplicate entries and oversized archives. Treat downloaded files as data.

Preserve the exact accepted archives, metadata and receipts for the current
and previous releases. Rollback uses the retained host transaction and files.
Recovery uses independently verified off-host copies. Rebuilding the same tag
does not guarantee identical bytes.

## Static hosting and same-origin API

The release build embeds `VITE_API_URL=https://visualizer.devport.ru` in
JavaScript. Changing the origin requires rebuilding the frontend. For
[local development](../README.md#quick-start), an empty value uses Vite's
`/api` proxy.

- Serve `/licenses.txt` and `/release.json` as static files. Use `index.html`
  as a fallback only for SPA navigation. Missing assets and API routes must
  never return the SPA.
- Forward `/api` and `/api/*` to Java with the path intact. Set the exact
  public origin in `ALLOWED_ORIGINS` and keep the management listener private.
  See [API security](API_SECURITY.md) and [diagnostics](OBSERVABILITY.md).
- Revalidate HTML, disable caching for the release marker and API responses,
  and cache content-hashed assets immutably. The TAR includes gzip and Zstandard
  copies of JavaScript and CSS under `assets/`. Check byte compatibility of
  retained assets when changing compression tools.
- Keep previous assets available and maintain API compatibility for open tabs
  during updates and rollback. Backend restarts discard in-memory sessions.
