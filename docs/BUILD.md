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

## Repeatable dedicated-server smoke (tester opt-in)

The `scripts/server_smoke.py` harness runs a **real** dedicated Fabric server only when a tester supplies a prepared local launcher and a new isolated test directory. It never downloads software, accepts an EULA, creates a network-facing server or accesses existing saves. Current verification is the harness's synthetic subprocess tests, **not** a Minecraft launch.

1. Prepare a dedicated directory outside the repository with Fabric server launcher for Minecraft 1.21.1 / Loader 0.16.14, installed server dependencies and the tested matching mod JARs in `mods/` (Core + Fabric API; optionally Terra and Core example). Use the remapped non-sources JARs only. Wildlife and Industry preview JARs are not mods.
2. Review Minecraft's EULA; if the tester chooses to accept it, prepare the normal `eula.txt` separately. Create `.jonacraft-disposable` containing exactly `disposable`. Confirm this directory is not an existing server or save.
3. Put these plain entries in `server.properties` (other simple settings may be present; use a free local port):
   ```properties
   server-ip=127.0.0.1
   online-mode=true
   enable-rcon=false
   enable-query=false
   level-name=jonacraft-smoke
   ```
4. From the repository root, run (Python 3 and Java 21):
   ```sh
   python scripts/server_smoke.py --directory /path/to/disposable-server --launcher fabric-server-launch.jar --terra --example
   ```
   Omit `--terra` or `--example` for installations without those optional mods. Run each combination in a fresh directory.
5. The script starts/stops the same newly created world three times, verifies Core scheduler initialization/counter reset, calendar day/time-of-day behavior, optional capability execution, and optional Terra preview digest across reload. It deliberately corrupts only that disposable world's calendar file while stopped, checks the failure preserves those bytes, then restores the original file. Log files are retained in the test directory; previous logs/worlds are never overwritten by a new run.

Harness regression tests (no actual Minecraft process): `python -m unittest discover -s scripts -p test_server_smoke.py -v`. Dedicated-server results still do not establish client, integrated singleplayer, registry visuals, optional optimization-mod interoperability or reference laptop FPS. Keep raw logs local; share sanitized technical evidence only.

## Atmosphere client probe
Build the Atmosphere mod along with Core and matching Fabric API, install its remapped non-sources JAR in a disposable client and (for independent dedicated startup testing) matching server. The first client session defaults to Off. With a clear view of exposed ground in rain, run local commands `/jonacraft_atmosphere performance`, `balanced`, `ultra` or `off`; `/jonacraft_atmosphere` reports tracked active count and cap. The command settings are session-local and have no server or persistent gameplay effects. Verify maximum counts, immediate Off removal, minimal vanilla particle setting, world-switch reset, no effects without rain and no missing sprite logs. Test Sodium and Lithium combinations and compare reference frame timing. These are pending visual smoke tests; compile success does not establish rendering. The source sprite is original and regenerates with `python atmosphere/asset-src/generate_splash.py --check`.

See PLATFORM_COMPATIBILITY.md for exact candidate optional-mod versions and evidence requirements.

## Development artifact manifest and size gate
After a clean Gradle check/build, run:
```sh
python scripts/audit_artifacts.py --destination build/verified-jars --commit "$(git rev-parse HEAD)"
```
On Windows PowerShell, use `--commit (git rev-parse HEAD)`. Choose a fresh destination; the tool never overwrites an earlier staging directory. CI uses the checked-out GitHub SHA (the test merge SHA for PR jobs). The audit validates exactly one runtime JAR per Fabric project, metadata and entrypoint bytecode, project license, module ownership, archive integrity, and SHA-256. Sources and JVM-only Wildlife/Industry preview JARs are excluded. The development example is explicitly marked separately; never include it in a player pack. CI uploads these four runtime JARs with their manifest only after the audit passes. The manifest measures project JAR bytes against a conservative decimal 5 GB budget; the final installed distribution including external dependencies remains unverified. These are development artifacts, not releases or evidence of game startup.
