# HashMap physical identity — Issue #55

HashMap now has one contract: schemaVersion=2, node-table-v2. There is no V1
projection/decoder. `id` tracks a logical entry; `objectId` tracks a physical Java
object. Structural links, bucket heads/roots and drawing endpoints use objectId.
Two objects for one entry may coexist in WORKING. The snapshot assembler captures
all five reference fields and places each physical object once; it never rewrites
the HashMap algorithm. Placement in a temporary area is not Java bucket ownership.
`linked=false` means outside a table chain, not necessarily removed.

## Local manual reproduction (never published)

Start the application with the [local scenarios profile and resources](../SCENARIOS.md#локальные-split).
Open [the standard workbench](http://127.0.0.1:5173/). Each local fixture
starts with capacity 64, sets up the split with real Java commands and captures the
final PUT as one session revision. The session's usual RESET constructor is preserved.

1. In **Готовые сценарии**, click **Локально: split 6/7** or **Локально: split 2/7**.
2. Below the diagram, click **К ключевому кадру**. The target is the first
   `TREE_DIRECTION` event with `context=TREEIFY` in the focused trace.
3. Select a visible **L3** node (6/7) or **L1** node (2/7). In the standard node
   inspector, use **Физическое представление записи** to switch between objects
   of this logical entry. The heading shows id; the fields show objectId and the
   exact pointers. IDs depend on prior operations; they are not fixed fixture labels.
4. **К выбранному узлу** in the standard diagram scrolls to either physical object.
   Dashed nodes labelled **вне цепочки** are temporary objects. Outgoing L/R edges
   retain physical targets, including cross-area links. The full unfiltered snapshot
   is shown; temporary objects can be below the remaining old-table buckets.
5. Use the ordinary forward/backward buttons, slider and history selector. Seek to
   the end (49 logical entries), return to the key split frame and inspect the
   preferred object again. Selection falls back to the live replacement while it
   is absent and restores it on rewind.

The trace starts with the final PUT and ends at `OPERATION_COMPLETED`.
The release JAR excludes both definitions. [Current isolation and resource checks](scenarios/baseline.md).

## Verification

- Core: exact asymmetric/mirrored splits 6/7, 2/7, 7/6, 7/2, 6/6, 7/7 and empty
  halves; every-frame pointer resolution/unique objects; direct comparison with
  the actual Java objects at observer callbacks; logical continuity/new physical
  identity on replacement; no ID reuse after engine RESET; existing randomized JDK
  differential and final red-black invariants retained.
- Backend: physical graph roundtrips for asymmetric and maximum splits; strict
  current wire fixture; missing/old/future version rejection before writes,
  scenarios and reset-to-ArrayList; full trace admission remains unchanged.
- Frontend: exact physical endpoints, cross-area edges, selection/fallback/rewind,
  duplicate-address rejection, retired encoding rejection, health check before POST.
- Browser: use the [manual desktop/mobile checks](../TESTING.md#ручная-приёмка-и-границы-покрытия-76).
  The original #55 Playwright checks were retired in #76.

## Resource probe

[Raw samples](hashmap-physical-identity.json): five isolated JVM/Node samples per
version, compared with main f3e8459. Temurin 21.0.13, Serial GC, Xmx256m;
Node 24.21.0 with explicit GC. Each JVM warms twice on the same 97-entry sequence.
Maximum-length escaped strings match the existing transport-budget test. History
retains the last 12 operations (1315 frames). Numbers below are local medians,
not a latency guarantee; GC/JIT and concurrent local work cause timing variation.

| Measure | main | Issue #55 |
|---|---:|---:|
| Final split steps | 990 | 990 |
| Compact bytes | 3,155,533 | 3,193,440 (+1.2%) |
| Node pool versions | 830 | 830 |
| Final execute including snapshots | 18.06 ms | 15.53 ms |
| Final compact encoding | 2.97 ms | 3.18 ms |
| Retained Java history heap | 14,007,416 B | 14,975,776 B |
| Retained decoded JS history heap | 3,586,120 B | 3,652,184 B |
| Decode all history frames | 4.14 ms | 20.70 ms |
| Layout all history frames | 44.56 ms | 45.80 ms |

The extra decode work validates unique physical IDs and link targets, not Java
algorithms. These whole-history times are not per-frame times. The existing
8 MiB compact response / 5000 pool-version guards still pass. No production limit
was changed. The asymmetric cases additionally assert a bounded physical graph.
The probe does not establish the absence of long-running leaks or an exhaustive
worst case across all legal sessions.

Reproduce the Java probe after building/installing the reactor and obtaining the
backend dependency classpath:

```sh
./mvnw -B install -DskipTests
./mvnw -pl backend dependency:build-classpath -Dmdep.outputFile=/tmp/hashmap-classpath
mkdir -p /tmp/hashmap-probe
java -Xmx256m -XX:+UseSerialGC \
  -cp "core/target/classes:backend/target/classes:$(cat /tmp/hashmap-classpath)" \
  scripts/HashMapIdentityBenchmark.java /tmp/hashmap-probe
frontend/node_modules/.bin/tsc frontend/src/features/hashmap/layout.ts \
  frontend/src/api/trace/hashmap.ts --outDir /tmp/hashmap-probe/js \
  --module commonjs --target es2022 --skipLibCheck
node --expose-gc scripts/measure-hashmap-frontend.cjs /tmp/hashmap-probe
```

Run the same helper against an isolated main checkout's target/classes for the
baseline (and compile that checkout's frontend files for its decoder/layout).

## Update order and old tabs

Update backend first, then frontend, then reload open tabs. Old HashMap requests
receive 426 API_VERSION_MISMATCH before state/revision changes. New frontend
checks health.hashMapSnapshotVersion before sending a write, so an old backend
receives no POST. The server additionally checks each request under the session
lock; reset checks source and target collection. If delivery is uncertain, the
existing recovery path performs GET only and blocks further writes when it cannot
reconcile. There is no automatic downgrade or replay. Neither update nor deployment
is performed by this change.

## Recorded local checks

- Maven clean verify: 24 core + 44 backend tests passed.
- Frontend: 73 unit tests passed; standard production build passed.
- Desktop/mobile development E2E: 70 passed; strict lifecycle: 2 passed.
- Production preview: 12 selected checks passed (4 dev execution cases skipped), including absence of local sidebar entries,
  the jump button, the exact build version and all public Java demos at every constructor setting.
- NODE_ENV=development build also passed the lab-exclusion assertion; normal build
  was restored afterwards. OpenAPI parsed and all local references resolved.
- Python script suite: 14 passed; profiling clients migrated to the required query
  version.

Chromium needed the already available local shared-library directory. This local
network drops connections to closed localhost ports rather than refusing them;
strict-suite auto-start used an external, temporary Node preload to bound ONLY
initial GET health/root readiness probes. It changes no application behavior or
test assertions and is not committed or needed in the normal CI environment.


The standard-UI follow-up additionally verifies switching physical representations
in TraceInspector, centering each copy, cancelling a preparation on collection
switch and stopping after a lost preparation response. It removes the standalone
page/CSS and duplicate session/playback/details components. CI runs these local
cases in Vite development mode as well as checking exclusion in production preview.
A response-admission refusal encountered during rapid local preparation motivated
pacing between preparation requests; it does not retry refused/unknown writes or
change backend quotas. Animation behavior and the Java algorithm are unchanged.
