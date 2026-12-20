# Platform compatibility evidence — 2026-12-20

## Working baseline, not a final platform lock
Minecraft Java 1.21.1; Fabric Loader 0.16.14, Fabric API 0.116.7+1.21.1, Loom 1.7.4, Gradle 8.8 and Java 21 (source of exact build pins: gradle.properties and build scripts). Both Linux and Windows compile, pure JVM verification and remapping pass at the Core/Terra material-probe commits. This does not establish game startup, runtime API compatibility, visual behavior or performance. The source branch uses Fabric lifecycle callbacks, command registration, item-group callbacks and registry entries; the pure samplers/brain/mill/budget should remain loader-independent.

## Confirmed published candidate releases (1.21.1)
Published release metadata was checked on 2026-12-20. These are comparison candidates, not claimed latest versions and not installed by this repository.

| Component | Fabric candidate | NeoForge counterpart | Intended fixture |
|---|---|---|---|
| Fabric API | [0.116.7+1.21.1](https://modrinth.com/mod/fabric-api/version/0.116.7%2B1.21.1) | NeoForge native API, not Fabric API | Baseline; CI compile only |
| Sodium | [0.6.13](https://modrinth.com/mod/sodium/version/u1OEbNKx) | [0.6.13](https://modrinth.com/mod/sodium/version/mc1.21.1-0.6.13-neoforge) | Client-only |
| Lithium | [0.15.1](https://modrinth.com/mod/lithium/version/E5eJVp4O) | [0.15.1](https://modrinth.com/mod/lithium/version/mc1.21.1-0.15.1-neoforge) | Server, integrated and client |
| GeckoLib | [4.7.6 Fabric](https://www.curseforge.com/minecraft/mc-mods/geckolib/files/6659009) | [4.7.6 NeoForge](https://www.curseforge.com/minecraft/mc-mods/geckolib/files/6659026) | Client/server animation library when animal/machine adapter exists |

Both loaders have published releases for these three optional libraries. Availability is not interoperability or an FPS measurement. For precise NeoForge JDK and registry/event setup, see [official 1.21.1 getting started](https://docs.neoforged.net/docs/1.21.1/gettingstarted/), [registries](https://docs.neoforged.net/docs/1.21.1/concepts/registries/) and [events](https://docs.neoforged.net/docs/1.21.1/concepts/events/). NeoForge also targets Java 21 in this line, but requires different registration and event adapter code. No NeoForge build/spike has been run yet. Do not fork all gameplay modules to duplicate loaders before a small isolated equivalent Core registration/tick/persistence spike.

## Test order and acceptance
1. Test Fabric + Fabric API alone in a fresh disposable 1.21.1 world; add Core, Core example, then Terra individually. Run the dedicated-server harness with corresponding optional flags. Record actual client launch and save/reload separately.
2. Repeat client with Sodium alone; server/integrated with Lithium alone; client + integrated with both. Run all-in-one with Atmosphere profiles and Terra materials; check registry/resource loading, shaderless rendering, unload/reset and identical authoritative gameplay.
3. Add GeckoLib only when a real animated entity/block adapter exists. Test dedicated server with no client-class link errors, then client animation and reload with all combinations. Do not bundle optional optimization jars or new dependencies into Core.
4. In a separate reversible NeoForge spike, pin a supported 1.21.1 NeoForge version from official release metadata at spike time, implement equivalent minimal registration, scheduler tick and persistence adapter, and run equivalent smoke and reference machine matrix. Compare maintainability, compatibility failures, identical workload median FPS, 1% lows, p95 MSPT and chunkgen latency. See VERIFICATION.md for fixed seed/routes and repeat counts.
5. Keep Fabric as the working baseline unless evidence demonstrates a material disadvantage; only lock platform after actual game and reference-hardware evidence. No external shader assumption; no mandatory external content or additional costs.

Evidence still pending: all optional-mod launches/interoperability, NeoForge build and comparative benchmarks, physical Ryzen 4650U/Vega 6 measurements, integrated singleplayer smoke, and total final distribution size. No source release tags or user settings changed.
