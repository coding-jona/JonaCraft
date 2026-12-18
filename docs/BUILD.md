# Build instructions (foundation alpha)
Development branch: dev/foundation. The initial Core is not a playable content mod.
Requirements: Java 21 JDK, Gradle 8.8, Internet access to official Maven and Mojang servers. Exact versions are provisional until CI and game smoke tests pass. No Gradle wrapper binary is checked in yet; CI provisions pinned Gradle. Generate and verify a standard wrapper later.
From the repository root:
```sh
gradle --no-daemon check build
gradle :core:runClient
```
The latter starts a Fabric development client when the environment supports graphics. Build output is under core/build/libs; install only the remapped non-sources JAR with the matching Minecraft/Fabric loader and Fabric API. No public release is approved yet.
CoreSelfTest covers bounded configuration, priority and fairness, stale-work guards, backpressure, exceptions, time budget, thread ownership, deterministic scoped seeds, module diagnostics, migration and typed capability lookup. Fabric lifecycle integration and reference-laptop benchmarks require additional verification.

The world state store is available during the server lifecycle; state format is versioned and atomic writes preserve prior data on unsupported atomic replacement. Modules are responsible for payload migrations. Pure-Java persistence tests cover missing state, corruption, replacement, limits and path validation.


## Optional development example
The sibling project `:core-example` under `examples/core-bridge` publishes a separate development-only mod. Its compile dependency uses Loom's namedElements configuration (see https://wiki.fabricmc.net/documentation:fabric_loom). It does not embed Core or contribute gameplay content.
Install Core and the example remapped JAR alongside the matching Fabric API into a disposable test instance. Open a new world and run `/jonacraft diagnostics` (read-only, rows capped). With commands enabled run `/jonacraft_example`; it queues one pure task and logs a deterministic demonstration value. Diagnostics should show the example module's counters. Stop and reopen the world; the session's counters should restart. Remove the example and check that Core still loads and its diagnostics work. This is a manual smoke protocol, not an already completed test. Never put the example in a release pack.
