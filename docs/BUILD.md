# Build instructions (foundation alpha)
Development branch: dev/foundation. The initial Core is not a playable content mod.
Requirements: Java 21 JDK and Internet access to the official Gradle, Maven and Mojang servers. The checked-in Gradle 8.8 wrapper downloads a checksum-pinned distribution; no global Gradle installation is required. See gradle/wrapper/PROVENANCE.md. Game compatibility remains provisional until smoke tests pass.
From the repository root:
```sh
./gradlew --no-daemon check build
./gradlew :core:runClient
```
On Windows, use `gradlew.bat` instead of `./gradlew`. The latter command starts a Fabric development client when the environment supports graphics. Build output is under core/build/libs; install only the remapped non-sources JAR with the matching Minecraft/Fabric loader and Fabric API. No public release is approved yet.
CoreSelfTest covers bounded configuration, priority and fairness, stale-work guards, backpressure, exceptions, time budget, thread ownership, deterministic scoped seeds, module diagnostics, migration and typed capability lookup. Fabric lifecycle integration and reference-laptop benchmarks require additional verification.

The world state store is available during the server lifecycle; state format is versioned and atomic writes preserve prior data on unsupported atomic replacement. Modules are responsible for payload migrations. Pure-Java persistence tests cover missing state, corruption, replacement, limits and path validation.


## Optional development example
The sibling project `:core-example` under `examples/core-bridge` publishes a separate development-only mod. Its compile dependency uses Loom's namedElements configuration (see https://wiki.fabricmc.net/documentation:fabric_loom). It does not embed Core or contribute gameplay content.
Install Core and the example remapped JAR alongside the matching Fabric API into a disposable test instance. Open a new world and run `/jonacraft diagnostics` (read-only, rows capped). With commands enabled run `/jonacraft_example`; it queues one pure task and logs a deterministic demonstration value. Diagnostics should show the example module's counters. Stop and reopen the world; the session's counters should restart. Remove the example and check that Core still loads and its diagnostics work. This is a manual smoke protocol, not an already completed test. Never put the example in a release pack.

## World calendar (Core capability v1)
Core provides `WorldCalendar.CAPABILITY` (read-only optional snapshot) and reports the current season in the diagnostics command. The first open of a world creates `jonacraft/core/calendar.jcs` relative to the save root with the simulation-time epoch and fixed 24-day season length. Subsequent reads use the persisted epoch and vanilla's saved Overworld game time (not time-of-day). No tick writes, no offline progress, no changes to gameplay. The first day is spring day 1 in diagnostics. Unknown or invalid data disables the calendar without replacing it. The fixed length is a temporary default; world-creation settings and season events remain future tasks.

Manual test (disposable save): verify spring day 1, use the normal time-of-day command and confirm the calendar does not jump, stop/reopen, then open a separate world and verify a fresh calendar. Test a malformed calendar file with a copied disposable save and verify the source bytes are preserved and diagnostics reports unavailable. This is a pending smoke protocol, not a passed game test.

## Terra registry/material smoke (pending)
Build with `./gradlew --no-daemon check build`. Terra now produces its own remapped mod JAR; install alongside matching Core and Fabric API in a disposable 1.21.1 instance. Start a client/server, open a default new Overworld, check Natural Blocks creative tab and `/give @s jonacraft_terra:forest_bark` (also forest_foliage and forest_ground). Place adjacent blocks in daylight, inspect 32x32 tiling and item models, switch English/German, break them in survival and verify one self-drop. Run `/jonacraft terra preview` with cheats, repeat at a fixed coordinate, reload the same world and compare the digest. The reported sample is a preview, not the actual generated column. Exercise Core diagnostics with and without Terra, verify reload and capture missing-model/registry warnings. No changes to existing saves are recommended. A normal world remains vanilla-generated, and these decorative blocks have no natural generation or survival acquisition route yet. The workflow artifacts are development-only, not releases.
