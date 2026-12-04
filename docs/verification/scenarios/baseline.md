# Pre-migration scenario baseline

Captured with the original Java engines from `3219c9425d2c7cea5b06ebd8284e724b69e0a3fc`.
`ScenarioBaselineTest` compares 144 SHA-256 fingerprints of canonical JSON,
covering every scenario with four session constructors per collection, on untouched
and previously used engines. Each fingerprint covers the complete scenario response
(including every frame, result and physical ID), the next ordinary RESET and the first
subsequent insertion. The golden fixture was captured before modifying the engines.

The original local frontend issued 51 requests (treeify, CLEAR, then 49 PUTs),
paced by 50 waits of 16 ms. It retained only the final trace in local history.
An in-process Java 21 measurement executed the same commands and compact-encoded and
JSON-serialized each response. The table uses the median of 20 repetitions following
one initial run. Bytes are uncompressed, with a 36-character UUID. Runtime excludes
HTTP, client delays and rendering.

| Fixture | Total bytes | Final bytes | Retained frames | Median engine + encoding |
| --- | ---: | ---: | ---: | ---: |
| 6/7 | 1,280,965 | 274,414 | 89 | 5.877 ms |
| 2/7 | 1,319,317 | 265,552 | 87 | 5.440 ms |

The old jump landed on `TREE_DIRECTION` with `context=TREEIFY` in the
final resize (RIGHT for 6/7, LEFT for 2/7), at index 11 for both.

## YAML result

A same-JVM comparison alternated both implementations, with 30 warm-up pairs
followed by 40 timed pairs per split. The legacy sequence executed the
baseline-verified treeify, CLEAR and 49 PUT operations and encoded all responses.
The YAML sequence executed one scenario and encoded its only response.

| Fixture | Scenario POSTs | Bytes (all responses) before → after | Median engine + encoding before → after |
| --- | ---: | ---: | ---: |
| 6/7 | 51 → 1 | 1,280,965 → 274,381 | 4.309 → 1.186 ms |
| 2/7 | 51 → 1 | 1,319,317 → 265,518 | 4.321 → 1.023 ms |

Both paths produce an identical trace after applying the old frontend history
label to the final PUT. History still retains one decoded trace with 89 or 87
frames and the existing 12-entry cap. The measurements compare the retained
trace payload and frame count, without inferring heap use or end-to-end latency.
The new path removes the 800 ms of scheduled client waits.

`LocalScenarioApiTest` verifies one revision, the focused trace, low-partition
untreeification and the usual RESET constructor. `ScenarioJarIT` inspects and
launches the repackaged backend with the local profile active. It checks the
bundled YAML definitions against the catalog, both languages, successful built-in execution,
catalog absence and rejected POSTs for both guessed local IDs.


The full Java and JAR verification also passed with a temporary nineteenth
public YAML file at HashMap order 10 and no registration changes. The test
proves that the fixed baseline guards the original IDs while valid new entries
can pass verification. The temporary example was removed from the candidate.
