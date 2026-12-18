# Foundation specification — draft 0.1

Status: planning, not implementation. Masterplan requirements take precedence.

## 1. Repository and release contract
A single Gradle multi-project repository; nine separately versioned Fabric mods. Initial layout:
```
JonaCraft/
  docs/
    MASTERPLAN.md
    FOUNDATION.md
    BACKLOG.md
    design/
  gradle/
  core/
  terra/
  atmosphere/
  wildlife/
  industry/
  automation/
  ascension/
  survival/
  interface/
  build.gradle.kts
  settings.gradle.kts
  gradle.properties
  gradlew
  gradlew.bat
  .github/workflows/
```
Layout is proposed; no files are implied to exist yet. Use a Java 21 toolchain and pin compatible Gradle, Loom, Minecraft, loader, API and optional libraries after validating the exact versions. Use official Mojang mappings. Reverse-DNS namespace draft: io.github.codingjona.jonacraft; unique mod IDs jonacraft_core, jonacraft_terra, etc. Content registry IDs use the owning module's namespace; never repurpose an existing ID. Main branch is the canonical design and stable work; implementation experiments use branches and PRs. Build each mod individually and publish tested releases. A pack manifest pins compatible module versions and dependencies. Keep assets original/licensed and record provenance. Do not redistribute Minecraft source or textures.

## 2. Dependency architecture
All mods depend on Core; each should function with Core alone unless a feature genuinely requires another module. Core must not depend on other JonaCraft modules. Cross-module contracts use small, versioned interfaces and capability lookup; optional listeners no-op when absent. Integration code validates identifiers and versions. Core owns shared time, task scheduling, data version, settings and diagnostics, not gameplay logic. Terra owns terrain and biome tags. Core provides calendar time; Atmosphere owns seasonal presentation and effects; other mods subscribe to season events. Wildlife owns animals; Survival owns player needs; Ascension owns player skills. Industry exposes resource/energy capabilities; Automation uses them, not machine internals. Interface uses read-only view data and validated server-side commands. Avoid loading client-only classes on the logical server even in singleplayer.

## 3. Simulation and persistence contract
- Integrated server is authoritative for progression, needs, weather gameplay, energy, inventories, creature AI and world mutations.
- Client owns visual quality, interpolated animation, audio and HUD. Render quality cannot silently change gameplay rules.
- Read or mutate world state only on the correct owning thread. Worker tasks operate on immutable snapshots or pure data; validate version, chunk availability, entity identity and permissions before applying results. Discard stale work.
- Budget work centrally, use bounded priority queues with fair scheduling, backpressure and per-module counters. No unbounded requests or permanent chunk tickets. Tick work defers when budgets are exceeded.
- Use deterministic scoped randomness seeded by world seed / coordinates / stable entity IDs. Avoid shared RNG contention. Chunk generation is pure where possible and yields consistent borders regardless of creation order.
- Persist versioned data using explicit codecs and validation; cap memories, energy values, entity counts and lists. Unknown IDs are handled explicitly with a recovery or informative error. Use atomic save transactions where possible. Test migrations and invalid data.
- Region summaries for unloaded terrain and species are statistical, not exact live entities. No implicit block mutations in unloaded chunks. Bound catch-up upon load and reconcile with actual population and state.
- Configuration categories: world creation (immutable after creation), gameplay rules (world save), client preferences (local). Warn about changes that invalidate worlds. Never promise arbitrary content mod removal from saves.

## 4. Performance acceptance design
Reference laptop: Ryzen 5 PRO 4650U, Vega 6, 16 GB dual channel. Baseline Java heap 6 GB, 1080p, no external shader, initially 8-12 view chunks, 6 simulation chunks. Treat these as proposed test settings. Measure vanilla, Fabric with API, optimization stack, Core, vertical slice, then feature modules individually and combined.
- Goal: >=45 FPS median in repeatable representative scenes, 1% lows tracked (provisional target >=30 FPS), 20 TPS with sustained p95 MSPT <50. Avoid repeated freezes during terrain exploration. No guarantee until tested on actual reference hardware.
- Test five fixed seeds, repeat three runs per test with warmup, document Java flags, resolution, settings, driver/OS, power profile, version and sample duration. Compare identical routes and workloads.
- Workloads: sparse plains, dense forest and water, chunk generation route, 100 nearby creatures, large cave, factory network of 250 then 1000 nodes, combined systems, 60-minute soak, save/reload.
- Record median, p95/p99 frametime, 1% lows, p95 MSPT, pending queue sizes, CPU/GPU usage where available, heap/RSS, GC pause, model/texture and storage size.
- Initial aspirational custom simulation budget in a normal scene: 8ms average combined per tick (Core 1, Wildlife 3, Industry/Automation 2, other gameplay 2). Reserve vanilla headroom; calibrate dynamically after profiling. Not fixed guaranteed budgets.
- Dynamic view distance changes using smoothed samples, cooldown/hysteresis, configured range; never endlessly oscillate. Visual quality degrades first (particles, puddles, wind/model detail). Simulations keep authoritative rules; far AI uses designed lower fidelity. Simulation distance changes must be explicit or negotiated through user configuration.

## 5. Foundation deliverable (0.0.1)
1. Validate build and launch with pinned dependencies; smoke-test optimization mod interoperability.
2. Gradle wrapper, toolchain, version catalog, split client/server source.
3. Core registration, configuration schema & default files, world data codec and scheduler, diagnostics counters.
4. Integration contract example: one sample module publishes a capability; absent/available capability tested.
5. Automated tests for queue bounds/fairness, reload, migrations, deterministic random, malformed configs; Fabric game tests for world load/quit and persistence.
6. GitHub Actions compile/test and publish build artifacts; wrapper integrity, dependency verification, least necessary permissions. No untested public release.
7. Update README and changelog with measured outcomes; record any failing checks instead of claiming success.

## 6. First playable vertical slice (0.1.x)
One custom forest biome, one contiguous mountain-valley test region, river prototype, three original plant/block texture variants, one creature with needs + memory, one mechanically powered machine, and a minimal diagnostics screen. Each has a simple progression path; validate save/reload and combined performance before content expansion. It may span modules without changing the feature roadmap. Avoid mass-generating assets before this gate.

## 7. Autonomous workflow
Use the masterplan and backlog as the source of truth. Make reversible design decisions, label untested hypotheses, commit small cohesive work. Do not change license, visibility, scope, user hardware settings, or spend money. During the design phase, produce specifications and acceptance criteria only; no implementation until explicitly started. On conflict, report blockers and preserve work. Verify repository writes and leave a concise handoff. No personal data in public files.
