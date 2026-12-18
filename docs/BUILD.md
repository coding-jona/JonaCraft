# Build instructions (foundation alpha)
Development branch: dev/foundation. The initial Core is not a playable content mod.
Requirements: Java 21 JDK, Gradle 8.8, Internet access to official Maven and Mojang servers. Exact versions are provisional until CI and game smoke tests pass. No Gradle wrapper binary is checked in yet; CI provisions pinned Gradle. Generate and verify a standard wrapper later.
From the repository root:
```sh
gradle --no-daemon check build
gradle :core:runClient
```
The latter starts a Fabric development client when the environment supports graphics. Build output is under core/build/libs; install only the remapped non-sources JAR with the matching Minecraft/Fabric loader and Fabric API. No public release is approved yet.
CoreSelfTest validates JVM-only configuration, queue fairness, backpressure, exceptions, time budget, thread ownership and typed capability lookup. Fabric lifecycle integration and reference-laptop benchmarks require additional verification.

The world state store is available during the server lifecycle; state format is versioned and atomic writes preserve prior data on unsupported atomic replacement. Modules are responsible for payload migrations. Pure-Java persistence tests cover missing state, corruption, replacement, limits and path validation.
