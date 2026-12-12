# Verified release artifacts

The public application repository owns product source, tests and credential-free
builds on GitHub-hosted Ubuntu 24.04. Delivery, environment policy, credentials
and recovery belong to the operator.

## Build from a release tag

After review, successful PR CI and owner-approved merge, select a reviewed
commit in main history with a supported source build contract. Create the approved
plain `X.Y.Z` tag and keep it fixed to that commit. The repository owner
dispatches **Build release** from literal main with optional `version`
(blank = numerically greatest plain X.Y.Z tag). The release job fixes the public HTTPS
origin to `https://visualizer.devport.ru`; no manual input is needed.
The build pins the selected tag's source SHA and checks main ancestry of both source and dispatch SHA independently. Other tags on the same commit and earlier successful builds are
allowed. [Version rules](VERSIONING.md) · [Release procedure](CI_CD.md#выпуск)

The job runs Python fixtures, Maven clean verify with Temurin 21, TypeScript/Vite and frontend
unit tests, builds assets for the configured origin and smokes the image made
from the tested JAR. It rechecks the remote tag before publishing both
artifacts.

| File | Contract |
| --- | --- |
| backend.jar | Exact verified executable JAR; build-info version equals the tag |
| frontend.tar | Static dist files; no symlinks/functions/workers or SPA-breaking 404 |
| release.json | Schema 1, repository, full SHA, version, API origin, file sizes and SHA-256 |

The bundle name is `release-v2-VERSION-SHA-ATTEMPT`, retained for 7 days. Frontend includes a
small /release.json marker containing SHA/version for delivery verification.
JavaScript and CSS under `assets/` are packaged alongside `.gz` and `.zst`
representations of the same bytes. The packager uses timestamp-free gzip and
single-threaded `zstd` with fixed settings. All variants share the provenance
and digest of `frontend.tar`. Preserve the original tar for delivery and
recovery. When updating compression tools, check byte compatibility for
retained content-hashed assets.
The packager normalizes tar timestamps/ownership and the Maven workflow fixes
outputTimestamp to the source commit timestamp. Do not assume independently
rebuilt bytes are interchangeable: preserve the original verified bundle.

The same release run also packages that exact tested JAR into a separately
verifiable `backend-image-v2-VERSION-SHA-ATTEMPT` artifact. The three-entry release ZIP and
schema above remain unchanged. Image format, digest/run binding, runtime checks
and release-identity constraints are specified in [the Java image contract](../docker/README.md).
Both artifacts are retained in Actions for 7 days. No image is published to a registry and neither artifact deploys on build/merge.

## Consumer trust boundary

A delivery consumer must validate the GitHub repository and workflow identity,
trusted owner manual dispatch, successful completed run, exact tag SHA and
main ancestry. UI builds use the exact title `Build release refs/heads/main (tag source v2)` and bind both source-qualified artifact names and manifest source identity to the actual dispatch run and attempt. Historical exact-tag builds retain the `Build release refs/tags/X.Y.Z` title and old attempt-qualified names. Retained main-dispatched builds use `release-SHA` and
`backend-image-SHA` with the existing legacy provenance checks. Reject
PR/fork/failed/expired/ambiguous artifacts.

Verify the download against GitHub's artifact archive digest and then each file
against release.json. Enforce bounded expansion, regular files, safe paths and
no duplicate names; treat all bytes as data. Check frontend API origin against
the destination environment and JAR/marker version against the selected tag.
Production credentials must never execute downloaded source, npm hooks or shell
scripts. Build and delivery run with separate privileges.

Consumers must keep the preceding frontend and already-open tabs compatible
with a backend update. Version equality alone does not prove API compatibility.
Restarts discard in-memory sessions. Preserve known-good bundle bytes beyond
Actions retention. For an expired build not yet deployed, dispatch a new build
of the same approved immutable tag; do not substitute rebuilt bytes for accepted
rollback material.
When publishing a GitHub Release for an existing tag, attach the same verified
`backend.jar`, `frontend.tar` and `release.json`. Production delivery is outside
this repository.

## Static hosting and same-origin API

The frontend is static output from Vite; it needs no Node.js process in production.
**Build release** sets `VITE_API_URL` to `https://visualizer.devport.ru`
at job scope. The existing setting is compiled into JavaScript; requests then use
`https://visualizer.devport.ru/api/v1/...`. Do not include `/api` or a trailing slash.
The manifest records this origin so delivery can reject a bundle for another target.
Changing a server environment variable cannot rewrite an already built frontend.
Older tags retain their original workflow inputs, including `api_origin` where required.

The operator serves `dist`, routes `/api` and `/api/*` to Java **without stripping
the path**, and returns `index.html` for SPA navigation. Keep API, `/release.json`,
and `/assets/*` outside the SPA fallback: missing assets/API must not return HTML.
Cache content-hashed assets immutably; revalidate HTML and disable caching for
`/release.json` and API responses. Hosting owns these headers; no Pages publishing
tool, `_headers` file, worker or functions are needed.

Keep preceding content-hashed assets available for open tabs and rollback.
Add the exact public site origin to backend `ALLOWED_ORIGINS`; the HTTPS origin
can still need explicit allowance when Java receives HTTP from the local proxy.
Retain previous allowed origins only for an agreed transition period. Wildcard
CORS is not supported. Never expose the separate management listener.

For local development, empty `VITE_API_URL` uses Vite's existing `/api` proxy.
That proxy is not included in production `dist`. Local builds need no hosting
account, credentials or environment file. See [local startup](../README.md#quick-start),
[API security](API_SECURITY.md) and [diagnostics](OBSERVABILITY.md).

## License and corresponding source materials

The build verifies runtime JAR digests, the frontend lockfile and the Dockerfile
against the reviewed license inventory. For releases containing the license
material generator it creates an additional license-materials-v1 Actions artifact.
The two delivery ZIPs keep their existing entry lists and schemas. The additional
artifact contains the exact tagged JCV source archive, reviewed license and
notice texts, and upstream source archives identified by SHA-256. The frontend
TAR contains the GPL text, third-party notices and a source link. The image's
notices and Ubuntu and Temurin source package inventory are included in the
separate license materials.

When distributing a release, make the source archives, license texts, notices
and linking permission available with the binaries for the same release.
Publish frontend notices and the corresponding source link where the browser
receives the application. Review the dependency licensing rules in CONTRIBUTING
when changing dependencies. Historical tags that predate the license generator
retain their existing build contract and require separately prepared materials.
