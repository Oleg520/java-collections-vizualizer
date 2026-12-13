# Third-party notices

## Scope

[LICENSE](LICENSE) covers the three modified OpenJDK files in full, including
their instrumentation and nested classes, under GPL-2.0-only WITH Classpath-exception-2.0.
Keep the headers and dated change notices. The exception permits linking
independent modules subject to their own terms. Distribution of the modified
library still requires compliance with GPLv2, including corresponding source
for binary distribution.

JCV's command dispatch (including `HashMapEngine`), snapshot assembly, protocol,
tests and browser visualizations are independently written. They call the adapted
algorithms, compare results or explain formulas and replay data. They do not
incorporate the OpenJDK implementation. Dependencies retain their own licenses.
Review the actual contents before distributing any JAR or image externally.

For source or license notices for an earlier binary, contact the maintainer
through [issue #115](https://github.com/Oleg520/java-collections-vizualizer/issues/115)
with the version and artifact name, if known. Earlier distributions retain
their applicable terms.

## HashMap

`core/src/main/java/dev/collectionsviz/core/collections/hashmap/InstrumentedHashMap.java` contains
adapted portions of OpenJDK 21 `java.util.HashMap`, copyright Oracle and/or its
affiliates. Upstream authors include Doug Lea, Josh Bloch, Arthur van Hoff and Neal Gafter.

- Repository: https://github.com/openjdk/jdk21u
- Source: `src/java.base/share/classes/java/util/HashMap.java`
- File revision: `3f3a1f534b7f2f5be6d7ded9d9832fa9394e763c`
- Retrieved: 2026-11-06
- SHA-256 of the unmodified upstream file:
  `71c8d82247c2736e9fbe3769f366e9bd250bc73ecf390749998e830201aaabf2`
- License: GNU General Public License, version 2, with the Classpath exception
  where designated by the upstream source header. See [LICENSE](LICENSE),
  [additional license information](licenses/OPENJDK_ADDITIONAL_LICENSE_INFO),
  and [assembly exception](licenses/OPENJDK_ASSEMBLY_EXCEPTION).

Adaptations: changed package and class name; retained the put/get/remove,
resize, treeification, tree split, tree search, insertion/deletion balancing
algorithms; omitted serialization, iterators, views, cloning, other Map methods,
and LinkedHashMap hooks. TreeNode directly extends Node. Added semantic event
calls, immutable snapshot observation, stable node identifiers, and exposure of
resize's temporary local nodes for visualization. Collection values are never
read from private JVM objects through reflection.

## ArrayList and growth sizing

`core/src/main/java/dev/collectionsviz/core/collections/arraylist/ArrayListEngine.java` adapts the
constructor markers, grow, add, indexed insertion/removal, get/set, clear,
indexOf, ensureCapacity and trimToSize algorithms from OpenJDK 21 ArrayList
(Josh Bloch and Neal Gafter).
The upstream Oracle copyright and GPL-2.0 with Classpath exception header is
preserved. This subset omits iterators, views, modCount/fail-fast behavior,
serialization, cloning, and methods outside the documented command set.
It adds input/resource validation, occurrence IDs, immutable snapshots,
semantic events, and teaching scenarios. No private JDK state is reflected.

- Tag: `jdk-21.0.5+11` in https://github.com/openjdk/jdk21u
- Retrieved: 2026-11-08
- Source: `src/java.base/share/classes/java/util/ArrayList.java`
- SHA-256: `c7db659273f9130e08b0d4508c34ff655e157b9ed48cdc7f5f5a2146ebb1c137`
- Sizing reference: `src/java.base/share/classes/jdk/internal/util/ArraysSupport.java`
- SHA-256: `e9981bbb7caaa1c4d15fb3be016c115d6b48a8456573e7bdd2ca3d8b7dbb9520`

The sizing reference is copyright (c) 2015, 2023, Oracle and/or its affiliates.
It carries the same GPLv2 and Classpath designation. `grownCapacity` uses the
bounded growth formula inside the adapted file, with long arithmetic.
Within the 256-slot teaching limit, sizing follows newLength's ordinary branch.
Requests above that limit are rejected before allocation; hugeLength/OOM paths
are intentionally outside the supported demonstration. Growth policy is an
OpenJDK implementation detail, not an ArrayList public API guarantee.

## LinkedList

`core/src/main/java/dev/collectionsviz/core/collections/linkedlist/LinkedListEngine.java`
adapts OpenJDK 21 `java.util.LinkedList` link, unlink, clear, indexed traversal
and value search (upstream author Josh Bloch). The preserved source header specifies GPL-2.0 with the
Classpath exception. This subset adds validation, node IDs, snapshots and
semantic events and omits iterators, modCount, bulk operations and serialization.

- Tag: `jdk-21.0.5+11` in https://github.com/openjdk/jdk21u
- Retrieved: 2026-12-10
- Source: `src/java.base/share/classes/java/util/LinkedList.java`
- SHA-256: `9f6aced35412c469ed49f59e4f201ef9c0eccd06b62bf45fafe87881aef24e20`

## Browser distribution

Serve the generated `/licenses.txt` alongside the SPA. The HTML links to it.
Vite collects licenses from bundled JavaScript modules, including transitive
dependencies. Lucide's file includes both ISC and Feather MIT terms. The build
adds the JCV MIT grant and Tailwind CSS license.

Motion DOM's MIT terms remain in the report. The browser build replaces only
its HSL converter with [independent JCV code](frontend/src/motionColor.ts)
using six hue sectors. The upstream module cites a
[gist](https://gist.github.com/mjackson/5311256) without a separate license.
The build checks the rendered module list. Recheck this substitution when
upgrading Motion. Earlier builds require separate assessment.

The single-entry build omits the unused Vite module preload polyfill.
The favicon and inline SVG
controls are original. Fonts are selected from the system.

When updating dependencies or assets, inspect the production chunks, CSS and
public files. Check the actual license texts in the packaged site, including
any new generated helpers, embedded assets and separate attribution files.
The lockfile also includes build tools that are not shipped to browsers.

## Apache Maven Wrapper 3.3.4

`mvnw` and `mvnw.cmd` are the unmodified Apache Maven Wrapper
[only-script distribution](https://repo.maven.apache.org/maven2/org/apache/maven/wrapper/maven-wrapper-distribution/3.3.4/).
See [Apache License 2.0](licenses/Apache-2.0.txt) and the
[upstream NOTICE](https://github.com/apache/maven-wrapper/blob/maven-wrapper-3.3.4/NOTICE).

> Apache Maven Wrapper
> Copyright 2013-2022 The Apache Software Foundation
>
> This product includes software developed at
> The Apache Software Foundation (http://www.apache.org/).
>
> The original idea and initial implementation of the maven-wrapper module is derived
> from the Gradle Wrapper which was written originally by Hans Dockter and Adam Murdoch.
> Copyright 2007 the original author or authors.
