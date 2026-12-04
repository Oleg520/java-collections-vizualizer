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
