# Verification — Core and vertical slice

Use this protocol to distinguish build success from game compatibility and hardware performance. No measurements are implied by this document.

## Core gate
- Run a clean pinned Java 21 / Gradle build on Linux and Windows; macOS optional until a tested distribution is requested. CI jobs must include check, build, remapJar and CoreSelfTest. Inspect actual job logs and artifacts; do not treat an artifact upload as gameplay evidence.
- Validate the checked-in Gradle wrapper (including wrapper JAR provenance and distribution checksum) using setup-gradle and a clean clone. See gradle/wrapper/PROVENANCE.md.
- Launch standalone Fabric development client and dedicated server with matching Minecraft 1.21.1, Fabric Loader and API. For initial integrated server test, create a new test world, stop, load it again, stop. Record Java/OS/mod versions and actual logs; verify scheduler/store lifecycle on every world session and no stale work. Use a disposable world only.
- Exercise Core alone, then a sample capability publisher, then Core + each vertical-slice module independently and together. On each, record missing optional dependency behavior. Test Fabric + Sodium, Fabric + Lithium, both, and GeckoLib where used; verify pinned versions before the test. Do not claim compatibility solely because dependency resolver succeeded.
- Test malformed configs, state corruption, migration rejection and missing files; preserve original save/config bytes on failure. Scheduler fairness, stale checks, queue and module bounds, and telemetry should have pure JVM tests. Smoke test requires actual Minecraft/Fabric, not stubs.
- Never commit test worlds or publish untested jars as Releases. Draft PR and private/local test results are sufficient during development.

## Reference hardware matrix
Reference: Ryzen 5 PRO 4650U, Vega 6, 16 GB dual channel. Proposed 6 GB Java heap (distinct from <=5 GB mod distribution), 1920x1080, 8/12 view chunks, 6 simulation chunks, no external shader. Record OS, driver, Java, actual memory, power profile, graphics settings, exact commits and optional mod versions. Do not change personal system settings.
Configurations: vanilla, Fabric API only, optimization stack, Core, each module, full slice. Same new-world seed and route for each comparison. Test fixed seeds 1, 42, -42, 764201, and -920175; choose final route coordinates after first visual seed inspection and commit the route description. Keep test scene and route identical for comparisons.
- Three repeats per scene after 60s warmup; 120s fixed-route sample, separately record chunk-generation route and stationary forest/rain scenes. Record median FPS, 1% lows, frame p95/p99, tick p95 MSPT, heap/RSS/GC, custom work queues and generation latency.
- Core gate: no launch/save errors, no growing Core queue during representative work, all pure tests pass. Slice gate: >=45 median FPS goal, >=30 1% low provisional, p95 MSPT <50ms and 20 TPS sustained; no repeated generation freezes.
- Combined stress: 100 nearby creatures, 250 then 1000 machine network nodes only when those features exist, 60-minute soak, save/reload.
- Record build size per remapped module and total; <=5 GB combined distribution. No benchmark or release claim until evidence exists.

Record each run with commit, OS/hardware, exact test command/route, duration, observed outcome, raw log/artifact link and failures. Missing hardware = pending, not passed.

## Dedicated server automated smoke harness
See [BUILD.md](BUILD.md) and `scripts/server_smoke.py`. The tester supplies a prepared launcher and explicit disposable fixture with independently accepted EULA; the script refuses existing world/logs and non-loopback or remote administration settings. Three sequential real server sessions, calendar reload and corrupt-data preservation, optional example task and Terra preview digest are checked if run with the actual game. Four synthetic subprocess/unit regression tests verify the harness itself, including failure on an overwritten corrupt payload; these are not game evidence. Actual client/integrated server, registry/asset visualization, Fabric GameTest and hardware measurements remain mandatory outstanding gates.
