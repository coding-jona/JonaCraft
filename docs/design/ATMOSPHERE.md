# Atmosphere — season, weather and visual quality design

Status: implementation-independent design for the first vertical slice. No graphics or performance claims. MASTERPLAN and FOUNDATION remain authoritative.

## Scope and separation
Atmosphere is an optional Fabric module depending on Core, not a mandatory shader pack. Terra may provide climate/biome tags, Wildlife/Industry may opt into calendar events via versioned Core APIs; absent modules must not cause linkage errors. Server calendar/gameplay rules and client visuals have separate settings. Core owns the canonical calendar; Atmosphere presents it. No client-only class is loaded on a dedicated server.

First slice: one original wind effect (nearby vegetation sways in rendered space) OR an original capped rain-splash effect if wind requires incompatible rendering hooks. Choose after a minimal compatibility probe. The effect never moves blocks, changes hitboxes, modifies random ticks or changes rain mechanics. Support Off, Performance, Balanced, Ultra with immediate client toggle. No mandatory external shader, new dimensions or horror effects.

## Calendar contract (proposed v1)
- Four seasons, 24 game days each, 96-day cycle; configurable world creation setting, persisted with schema and generation-independent calendar epoch.
- Calendar advances from authoritative elapsed simulation time, not wall-clock/offline time; do not jump on sleep or time-of-day commands unless a later explicit rule says so. Use whole ticks and nonnegative long counters; test boundaries and reload.
- Expose immutable snapshot (season, day-in-season, normalized progress, revision); dispatch only transition events with stable season index. Consumers query snapshot after world load rather than depending on delivery of historical events. No scan of every block on a transition.
- Optional gameplay effects, e.g. growth-rate multiplier, update through validated bounded hooks, not client packets. Initial slice has visual-only weather and a calendar display; seasonal gameplay not complete yet.

## Rendering and assets
Use original authored/generated artwork only, with source files, creator, date and license/provenance tracked in a manifest. No copying/recoloring distributed Minecraft texture images. Initially produce three 32x32 original forest assets (bark, foliage, ground cover) with consistent color palette and tile edge checks; 64x64 reserved for visibly benefiting surfaces. Bake static detail and reuse atlases. Do not generate full replacement assets until the three-asset pipeline is tested.
- Wind phase from position, world time and a smooth deterministic low-frequency field. Render displacement bounded (provisional up to 0.06 blocks at tips, zero at plant base), fade at distance. Prefer shared material/uniform over per-plant ticking or entity creation. Avoid mesh rebuilds each frame. If Sodium-compatible hook cannot be verified, ship only the splash prototype with no shader modifications.
- Rain splash: sample camera-near loaded surfaces only; cap candidates and active particles; spawn at valid exposed rain locations. No full radius scan, no persistent block state. Puddles eventually use bounded surface decals, not fluid block mutation.
- Sky and fog later: bounded draw calls, daylight and season palettes, no mandatory postprocessing. Preserve visibility/accessibility, reduced motion and effects-off options.

| Profile | Splash candidates/tick (max) | Active particles (max) | Wind distance |
|---|---:|---:|---:|
| Off | 0 | 0 | 0 |
| Performance | 4 | 32 | 12 blocks |
| Balanced | 8 | 64 | 24 blocks |
| Ultra | 16 | 128 | 40 blocks |

These are conservative prototype limits, not measured optimum. Enforce caps regardless of frame rate. Skip work when world/camera unavailable; clear client caches on disconnect. Weather logic stays unchanged when any effect is disabled. Offer reduced motion independently.

## Dynamic quality and performance
Measure median FPS, p95/p99 frametime, 1% lows, render settings, heap/RSS and GPU time if available. Compare the same seed, position, weather and camera route with effect off/on at 1080p on Ryzen 4650U/Vega 6. Initial gate: target >=45 median FPS for combined slice; no claim until measured. Prefer visual downgrade (particles then wind radius) before user-consented render-distance adaptation. Smooth frame-time measurements, use hysteresis and cooldown; no simulation-distance or gameplay change. Test client-only mode and Fabric + Sodium/Lithium separately. Distribution goal <=5 GB combined JonaCraft mod assets/JARs, not a Java heap cap.

## Acceptance checklist
1. Clean independent Atmosphere + Core build; client startup and headless server startup without client-class linkage. With and without optional Terra/optimization mods; verify exact versions.
2. Repeat a fixed rain/wind scene, toggle effect off and observe no residual particles/displacement; check active counts never exceed cap even after slow frame.
3. Save/reload and switch worlds: calendar state and client revision reset correctly, no cross-world cache, old or malformed schema fails predictably.
4. Same gameplay outcome for all quality profiles; no server workload from cosmetic effect.
5. Three original textures pass dimensions, alpha, tiling and model reference checks; archive provenance for each. Visually inspect in-game at distance and near.
6. Record performance against baseline with repeatable route and at least three repeats; retain failed measurements; no public release until smoke and combined tests.

## First Fabric rain-splash probe (alpha.1)
The module now registers an original 32×32 translucent sprite with a short-lived client-only cosmetic particle. Common and client code use split source sets. Client samples at most 4/8/16 candidate columns per unpaused tick at the configured 12/24/40 block radius, rejects unloaded chunks before heightmaps, requires exposed rain, empty air and sturdy loaded surface near camera height. No block writes, packets, shader hook, or authoritative weather changes. Off is the safe initial session default; local `/jonacraft_atmosphere off|performance|balanced|ultra` selects profile, with vanilla Minimal setting suppressing the effect. Pool cap is 0/32/64/128, old effects are removed on profile downgrade or world change, and lifetime is at most 12 ticks. Profile is not persisted; actual appearance, dedicated startup, shaderless Sodium compatibility and frame-time effect remain untested. Sprite source is in atmosphere/asset-src. API references: [Fabric 1.21.1 particle registration guide](https://github.com/FabricMC/fabric-docs/blob/main/versions/1.21.1/develop/rendering/particles/creating-particles.md) and [1.21.1 particle engine mapping](https://mappings.dev/1.21.1/net/minecraft/client/particle/ParticleEngine.html). The implementation is original, not copied from the example. No seasonal gameplay yet.
