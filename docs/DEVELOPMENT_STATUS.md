# Implementation status — 2026-12-19
Development authorized by Jona; working branch dev/foundation, draft PR #1. Main remains the documented baseline. No playable content release.

## Verified CI evidence
- Initial persistence foundation: commit 94c18c5d4de457d933e7652a345b4aa426c3f982, [PR run 4](https://github.com/coding-jona/JonaCraft/actions/runs/50196642714): Linux build, remapJar, artifact and 48 CoreSelfTest checks passed.
- Scheduler priority, stale guard, per-module cancellation and bounded counters: f172efba26d6cc2aa3aa387afd4234948da32c9f, [PR run 6](https://github.com/coding-jona/JonaCraft/actions/runs/50197403820): 334 checks, build and remapJar passed.
- Config byte limit/UTF-8 validation, explicit bounded migration and scoped deterministic seeds: 8baa934a1d095b32d4ada688fd325e0f9d122a63, [PR run 8](https://github.com/coding-jona/JonaCraft/actions/runs/50197818763): 355 checks and full builds on Linux and Windows.
- Diagnostic command, optional independent development example: 6225cc10b2b8b64ab9130c3395d6afe1332a1e7d, [PR run 10](https://github.com/coding-jona/JonaCraft/actions/runs/50198145860): 381 checks, remapped Core and example JARs on Linux and Windows. This verifies build/linkage, not in-game command execution.
- Official Gradle wrapper 8.8: 884027dc9bf4f4c2f02c7990755406ef097c2d32. JAR hash manually matched official checksum, scripts' Git object hashes matched upstream v8.8.0, shell syntax validated; [PR run 12](https://github.com/coding-jona/JonaCraft/actions/runs/50198373700) Linux succeeded, Windows pending at this writing.
- Terra Java-only deterministic mountain/valley preview: commit 8ba885e742a5447130f49b5b90432e8f71c4781e, [PR run 14](https://github.com/coding-jona/JonaCraft/actions/runs/50198818310): Linux and Windows full builds, remapJar, 381 Core and 323219 Terra checks passed (job logs inspected). It does not generate Minecraft worlds.
- Calendar increment: local OpenJDK 21 compiler (`-source 21 -target 21`), CoreSelfTest 405 checks and TerrainSelfTest 323219 checks passed. Fabric adapter/Gradle CI pending at commit time; actual game launch still pending.

## Decisions and limits
- 256 module IDs per session for bounded diagnostics; 3 urgent tasks at most before normal work in the same module, inter-module round-robin always; validity guards count against dequeue/elapsed budget. Counters exclude stale tasks from executed and include throwing guards as failed attempts.
- Calendar capability v1: persisted epoch and fixed season length, authoritative Overworld game time, no per-tick disk writes; unavailable on malformed/future data without rewriting it. Season transition dispatch and configurable world-creation settings deferred. Minecraft adapter requires CI and a disposable-world smoke test.
- Migration helper does not overwrite existing data; modules validate and explicitly commit the result. No automatic migration of unknown future versions.
- Atmosphere prototype design and reference test protocol documented. No external shader requirement, no foreign game assets.
- Build platform baseline remains Minecraft 1.21.1 / Fabric / Java 21; Linux and Windows compile compatibility verified; actual client/server and optimization mod compatibility still pending. No changes to user's system, license, visibility or release status.

## Next gates
1. Inspect latest CI; resolve any failures before adding features. Prior Linux/Windows wrapper and Terra checks are green.
2. Actual Minecraft client/server startup, Core + example commands, world close/reopen and state-store lifecycle; Fabric GameTest integration with explicit test environment and EULA handled by tester. Verify GeckoLib/Sodium/Lithium versions and combinations; compare Fabric vs NeoForge using actual evidence before final platform lock.
3. Implement Terra world preset and connect preview to actual terrain/biome generation only after integration tests; inspect fixed seeds and generation-order seams. Add original three forest assets and bounded Climate/hydrology tests.
4. Then Wildlife wolf needs/memory, Industry mechanical mill and one optional Atmosphere effect; combine and test in a disposable world. No new dimension, horror, vehicle or human-NPC simulation.
5. Reference laptop 45 FPS / 20 TPS and <=5 GB distribution remain unmeasured; execute docs/VERIFICATION.md before a release. Continue roadmap only after evidence-based gates.
