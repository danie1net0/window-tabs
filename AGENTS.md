# Window Tabs

IntelliJ Platform plugin (Kotlin) that shows open projects as tabs at the top of each IDE window. Targets every
JetBrains IDE 2024.3+ (Android Studio included); compiled and tested against IntelliJ IDEA 2024.3.6 (`platformVersion`
in `gradle.properties`), with the Kotlin API pinned to 2.0, the stdlib that 2024.3 bundles.

## Commands

- `./gradlew check`: ktlint, detekt, tests and the 100% line/branch coverage gate (Kover). Must pass before a commit.
- `./gradlew ktlintFormat`: fixes style.
- `./gradlew verifyPlugin`: plugin verifier against the oldest platform and the newest IDE of each family
  (`verifyIdes` in `gradle.properties`; downloads several GB the first time).
- `./gradlew buildPlugin`: zip in `build/distributions/`.
- `scripts/check-mutations.sh`: mutation testing (PIT) of the classes changed since `origin/master`; no mutant may
  survive, and the `mutation` CI job runs it on every merge request. `MUTATION_SCOPE=all` mutates everything, and so
  does a change to the gate itself (the script, the build scripts, `gradle.properties` or `mutation-filter/`). It runs
  niced, three JVMs at a time, each a light IDE held to two cores: do not raise `MUTATION_THREADS` past 4 on a shared
  machine, and do not run it next to another heavy job. The report is in `build/reports/pitest/`.

Gradle needs JDK 21+ (`JAVA_HOME`); detekt's JDK 21 toolchain is downloaded by the foojay resolver if missing.

## Rules

- Every class gets its own test file, mirroring its path under `src/test`.
- New or changed code keeps 100% line and branch coverage; no exclusions in the Kover config.
- No mutant survives in new or changed code. `mutation-filter/` is a Gradle module of its own, outside the plugin:
  the PIT filter that drops the one kind of mutant only the Kotlin compiler produces (a `() -> Unit` lambda returning
  null; the null checks of `kotlin.jvm.internal` are left out by `avoidCallsTo`). A mutant that is equivalent for any
  other reason is not filtered: the code is rewritten until it is gone.
- Compiler warnings are errors; do not suppress detekt or ktlint findings without a reason in a comment.
- Platform tests extend `WindowTabsTestCase` (heavy test case with real projects). Window and focus calls that need
  real frames go through `fakeWindowManager()` / `fakeFrame()`, never through a real `JFrame`.
- Only platform API present in 2024.3 may be used; `verifyPlugin` against `IU-2024.3.6` catches anything newer.
- Windows runs the tests on GitHub Actions (`.github/workflows/windows.yml`), from the GitHub mirror.
- No internal platform API (`@ApiStatus.Internal`): JetBrains Marketplace turns down an update that calls it, and
  `verifyPlugin` fails on any such usage. The `ideRootPaneNorth` extension point of the tab strip, which JetBrains
  marks as internal, is the one piece the verifier does not count; check its report after upgrading the platform.

## Releases

1. Move the `[Unreleased]` notes in `CHANGELOG.md` under the new version and bump `pluginVersion` in `gradle.properties`.
2. Push a `vX.Y.Z` tag matching `pluginVersion`. The `sign`, `gitlab-release` and `marketplace` jobs sign the zip,
   open a GitLab release with the notes only and upload the zip to JetBrains Marketplace, the only place users get it.
3. Signing reads the protected CI variables `CERTIFICATE_CHAIN_FILE`, `PRIVATE_KEY_FILE` (file type) and
   `PRIVATE_KEY_PASSWORD`; Marketplace publishing reads `PUBLISH_TOKEN`. Without them the plugin builds unsigned.
