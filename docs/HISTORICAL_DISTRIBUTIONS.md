# Historical JCV binary distributions

Snapshot of Oleg520/java-collections-vizualizer on 2026-12-13 UTC.
This is a removal proposal for owner review. No deletion is authorized.
Changing the license for new work or withdrawing downloads cannot resolve
obligations to earlier recipients.

## Exact removal candidates

Of ten [GitHub Releases](https://github.com/Oleg520/java-collections-vizualizer/releases),
three have uploaded assets. Remove only the seven binary assets identified below.

| Tag | Release ID (keep) | backend.jar | frontend.tar | image.tar.gz |
| --- | --- | --- | --- | --- |
| 0.3.3 | 440299014 | 731261810 | 731261807 | — |
| 0.3.8 | 442847996 | 739211446 | 739211438 | — |
| 0.3.9 | 447095577 | 755010316 | 755010325 | 755010323 |

Keep all release records and notes, all tags and source history, GitHub source
downloads, all three release.json files, image.json and SHA256SUMS. The latter
document the original bytes. Preserve all licenses, notices and source materials.

The entire public Actions artifact listing contained six ZIPs. Each row gives
the two artifact IDs for a single Build release attempt. Both ZIPs contain
binaries. Preserve their manifests separately before expiry.

| Tag | Run | Attempt | release-v2 | backend-image-v2 | Expiry UTC |
| --- | --- | --- | --- | --- | --- |
| 0.5.0 | 48837685940 | 2 | 16551314518 | 16552104290 | Dec 18 17:41 |
| 0.5.0 | 48873575793 | 1 | 16569436554 | 16568397097 | Dec 18 20:56 |
| 0.5.1 | 48949672595 | 1 | 16606520883 | 16606376109 | Dec 19 07:59 |

Earlier successful upload logs also identify 0.3.4, 0.3.5 and 0.3.7
(runs 42918814652, 42989400138 and 43057157771), 0.3.10 (46261525885 and
46856087837), 0.3.11 (46879784694), 0.3.12 (47334763771) and 0.4.0
(47524245682). These uploads are absent from the listing. Include them in
remediation even where only build evidence survives. Check partial uploads,
old hosting and mirrors separately. A tag alone does not establish distribution.

## Findings and remediation

All listed downloads were inspected offline. GitHub SHA-256 digests, release
manifest hashes and tag commits matched. Each image contained the recorded JAR.
Downloads include this audit and cannot identify all prior recipients.

1. **Preserve evidence now.** Retain privately the original manifests, archive
   digests, tag and build identities, run logs, dependency versions, embedded
   licenses and notices, and any source offers. Keep exact copies needed for
   recovery and investigation outside expiring storage. Record gaps by attempt.
2. **Browser.** None of the six frontend TARs supplied a license file or full
   MIT terms in JS/CSS. Reconstruct each build's bundled dependencies and
   assets from its lockfile and output. Supply version-specific attribution,
   permission and warranty texts, including React, Motion, icons and CSS where
   present. Check affected Motion DOM builds for the earlier HSL converter
   and resolve its provenance separately. Replacing it in a new bundle does
   not change historical copies. Include historical JCV GPL terms and matching frontend source,
   build scripts and lockfile. Cover previously served sites and retained
   assets, including rollback versions. Prioritize correcting the live site
   under separate deployment approval.
3. **Executable.** The six JARs lack top-level license materials and their core
   JARs lack the JCV/OpenJDK texts. Inventory the actual Boot loader and 41
   or 42 nested JARs per build. Preserve embedded notices and fill gaps from
   matching upstream releases. Include Apache license and applicable NOTICE
   entries, and check source and relinking conditions for the selected Logback
   and other dependency license options. Review historical GPLv2-only linkage
   with Apache-licensed dependencies with counsel. The Classpath Exception
   cannot be presumed for all historical JCV code. Obtain any missing permissions
   or resolve incompatibilities with rights holders before redistribution.
4. **Images.** All four contain Temurin 21.0.13 on Ubuntu Noble
   (`eclipse-temurin:21-jre-noble@sha256:42b0171b55ff43cbb258de3a1c4a81cb11a96c15b2d8d9a9284a252c1d038605`).
   Check each layer, JRE legal directory and package database. Recover the
   matching JDK, distro and added package sources, patches, build recipes and
   notices for covered components, including material removed in later layers.
5. **Provide a remedy.** Prepare per-build corresponding source including
   modifications, interfaces and compilation/installation scripts. Verify
   against archived bytes and document missing inputs. With legal review and
   separate owner approval, make notices and source available to recipients
   with equivalent access at the download location where possible. Maintain
   a durable contact and fulfill any existing offers for their applicable term.
   A tag link or a new offer alone cannot establish past compliance. Track
   notification, source availability, unresolved rights and closure per build.
   See [GPLv2 sections 1–4 and the exception](../LICENSE).

## Dependency checks and removal procedure

Public Verify and Verify image build from source. Public Build release is
disabled before checkout. The operator's reviewed cutover (Infra #106,
commit `b79f7d0`) uses private build output and verifies the exact attempt.
Rollback reads the retained host transaction and current/previous bytes.
Recovery verifies retained archives and off-host copies, including legacy
provenance. Neither path requires downloading these public binaries. Keep
source tags, run records, receipts and private accepted bytes intact.
Isolated rollback and recovery tests covered lost build storage. They do
not establish the health of live backups.

1. Before approval, re-enumerate with the read-only commands below. Match
   repository, ID, name, release/tag or run/attempt, size and digest against
   preserved evidence. Mark expired IDs absent. Stop on mismatches or new
   candidates. Confirm the public build gate remains disabled, no pending
   delivery references these downloads and both retained slots and their
   recovery copies verify independently. Match both host slots to the durable
   transaction, original ZIPs, receipts, JAR, frontend and image digests.
   Require a stable off-host manifest matching the host and verify every
   referenced object by read-back. Stop on pending publication or a changed
   selection. This integrity check does not exercise decryption or restore.
   Never replace accepted bytes by a rebuild.
2. Obtain explicit owner approval for the remaining IDs and evidence retention.
   Only then use GitHub's individual [release asset](https://docs.github.com/en/rest/releases/assets#delete-a-release-asset)
   and [Actions artifact](https://docs.github.com/en/rest/actions/artifacts#delete-an-artifact)
   endpoints. Log each result. Do not delete releases, runs, tags, caches,
   source, private storage or recovery data.
3. Repeat the inventory. Verify the approved IDs are gone, release notes and
   tag targets unchanged, source and retained metadata accessible, and recovery
   evidence unchanged. Record the UTC time and outstanding remediation.

```sh
gh api --paginate 'repos/Oleg520/java-collections-vizualizer/releases?per_page=100'
gh api --paginate 'repos/Oleg520/java-collections-vizualizer/actions/artifacts?per_page=100'
gh variable get JCV_PUBLIC_BINARY_BUILD -R Oleg520/java-collections-vizualizer
```
