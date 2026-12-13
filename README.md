# Java Collections Visualizer

[Русская версия](README.ru.md) · **[Live demo](https://visualizer.devport.ru)**

Explore how Java collections work, one operation at a time. Run a command or a
prepared scenario and step through the changes to the underlying data structure.
The interface is available in English and Russian.

This is an instrumented teaching implementation based on OpenJDK 21 algorithms.
It executes Java code and records events as it runs; it does not inspect private
JVM objects or read `java.util` internals through reflection.

## Explore the collections

- **HashMap:** put, get, remove, clear and reset; collisions, bucket chains,
  resizing and splitting, treeification and red-black tree balancing. Nine scenarios.
- **ArrayList:** add, indexed add/get/set/remove, indexOf, clear, reset,
  ensureCapacity and trimToSize. Watch shifts and buffer growth; choose a default,
  zero-capacity or positive-capacity constructor. Nine scenarios.
- **LinkedList:** indexed and deque operations, search in both directions,
  removal by value, clear and reset. Follow node links and individual field writes.
  Eight scenarios.

Lists accept String, Integer and null elements. HashMap accepts String, Integer,
null and controlled-hash keys, with String or null values. Replay the latest operation or complete scenario,
seek through steps, change speed and inspect the diagram. Playback is local.

![HashMap visualization](docs/screenshots/hashmap.png)
![ArrayList visualization](docs/screenshots/arraylist.png)
![LinkedList visualization](docs/screenshots/linkedlist.png)

## Architecture

`core/` runs the instrumented Java algorithms and creates immutable snapshots and
traces. `backend/` exposes the Spring Boot API and isolated in-memory sessions.
`frontend/` uses React, TypeScript and SVG to lay out and replay the trace.
See [architecture](docs/ARCHITECTURE.md) and the [API contract](docs/API.md).

## Quick start

You need Git, JDK 21, Node.js 22.12+ in the 22 line or Node.js 24+, npm and a
POSIX shell. On Windows use WSL or Git Bash. Maven Wrapper downloads Maven on
first use. A Git checkout and network access for dependencies are required.

```sh
git clone https://github.com/Oleg520/java-collections-vizualizer.git
cd java-collections-vizualizer
./mvnw -B clean install -DskipTests
npm --prefix frontend ci
./mvnw -pl backend spring-boot:run
```

In another terminal, from the project root:

```sh
npm --prefix frontend run dev
```

Open <http://127.0.0.1:5173>. Vite proxies `/api` to the backend on port 8080.
After changing Java code, stop the backend, repeat `clean install` and restart it.
See [local setup and troubleshooting](README.ru.md#быстрый-запуск) for details.

## Documentation and contributing

- [Architecture](docs/ARCHITECTURE.md), [API](docs/API.md), [OpenAPI](docs/openapi.yml) and [scenarios](docs/SCENARIOS.md)
- [Testing](docs/TESTING.md), [CI/CD](docs/CI_CD.md) and [changelog](CHANGELOG.md)
- [Contributing](CONTRIBUTING.md) and [release artifacts](docs/RELEASE_ARTIFACTS.md)

Most detailed documentation is currently in Russian. Contributions are welcome;
please read the contribution guide before opening an issue or pull request.
Sessions are held in memory and disappear on backend restart; traces disappear
on page reload. Collection sizes are deliberately bounded for teaching.

## License

Independently authored JCV code, documentation and scripts are MIT licensed.
The three OpenJDK adaptations, including JCV changes, remain under
GPL-2.0-only WITH Classpath-exception-2.0. See [LICENSE](LICENSE) for the
file boundaries and [third-party notices](THIRD_PARTY_NOTICES.md) for
provenance and browser distribution (`/licenses.txt`).
