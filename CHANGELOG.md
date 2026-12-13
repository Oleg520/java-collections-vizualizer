# Changelog

## Unreleased

## 0.5.3

- Consolidate current product and maintenance guides, archive historical
  reports and keep the three current collection screenshots ([#119](https://github.com/Oleg520/java-collections-vizualizer/issues/119)).

## 0.5.2

- License independent JCV work under MIT, preserve GPLv2 with the Classpath
  Exception for OpenJDK adaptations and include browser distribution notices
  ([#115](https://github.com/Oleg520/java-collections-vizualizer/issues/115)).

- Allow the owner to retire public CI binary builds after the private Infra
  build is qualified ([Infra #106](https://github.com/Oleg520/infra/issues/106)).

## 0.5.1

- Update Jackson to 2.21.8 and embedded Tomcat to 10.1.62 to address
  dependency security advisories ([#111](https://github.com/Oleg520/java-collections-vizualizer/issues/111)).

- Refresh the public English and Russian documentation and collection screenshots.

- Include gzip and Zstandard copies of released JavaScript and CSS assets in
  the verified frontend archive
  ([#107](https://github.com/Oleg520/java-collections-vizualizer/issues/107)).

- Run Verify, Verify image and Build release on GitHub-hosted Ubuntu 24.04 with
  Temurin 21, including Verify for documentation-only pull requests
  ([#104](https://github.com/Oleg520/java-collections-vizualizer/issues/104)).

## 0.5.0

- Add LinkedList with indexed and deque operations and eight RU/EN scenarios.
  Show individual OpenJDK field writes, traversal and comparison steps, and
  physical links in intermediate frames. Show nodes in a single row with
  direct neighbor links, curved bypass links, and explicit null markers.
  Animate the insertion slot at allocation and trace each observable
  constructor field write.
- Recover the actual collection and revision after a lost collection-switch
  response. Advertise the LinkedList snapshot capability before writes.

## 0.4.0

- Remove operation history from the workbench. The player and inspector retain
  the latest successful operation or complete scenario. Replaying earlier frames
  is local, and new commands use the current Java session state
  ([#53](https://github.com/Oleg520/java-collections-vizualizer/issues/53)).

- Improve contrast for inspector event numbers and explanations, and expose the
  selected Events or Algorithm tab to assistive technology. The tab switcher
  supports arrow keys, Home and End
  ([#51](https://github.com/Oleg520/java-collections-vizualizer/issues/51)).
- Correct the OpenAPI description to list nine HashMap scenarios
  ([#51](https://github.com/Oleg520/java-collections-vizualizer/issues/51)).

## 0.3.12 — 04.12.2026

- Move all 18 built-in scenarios and their Russian and English metadata to a
  backend-owned YAML catalog. A new scenario using supported operations needs
  one YAML file. Remove the manual split scenarios from the workbench and
  retain automated structural and compact-trace coverage ([#60](https://github.com/Oleg520/java-collections-vizualizer/issues/60)).

## 0.3.11 — 02.12.2026

- Add the ninth HashMap scenario, Bucket lifecycle, in Russian and English.
  It shows two resizes (16 → 32 → 64), treeification, and removal back to a
  two-node list before the bucket empties ([#89](https://github.com/Oleg520/java-collections-vizualizer/issues/89)).

- Remove the manual API origin input from Build release; use the configured
  production origin while preserving artifact validation ([#86](https://github.com/Oleg520/java-collections-vizualizer/issues/86)).

## 0.3.10 — 29.11.2026

- Standardize application CI on the persistent DevPort runner, separate container
  verification from routine Verify, and build releases manually from an exact
  tag in main history.
- Replace automated browser checks with retained Java/API/Vitest regressions,
  focused local playback and split tests, and documented manual UI acceptance.
- Remove IntelliJ-based Java formatting from Maven and CI; retain changed-file
  frontend Prettier checks and document local formatting commands.
- Use the provisioned JDK 21 on the persistent runner and keep Docker smoke
  resource ownership labels separate from image metadata.
- Recheck the selected remote tag before building and uploading artifacts.
  Allow repeat builds and multiple versions on one commit. The selected tag
  drives Maven, JAR, frontend and image metadata, and both artifact names include
  the run attempt ([#83](https://github.com/Oleg520/java-collections-vizualizer/issues/83)).
