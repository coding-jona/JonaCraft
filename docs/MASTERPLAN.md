# JonaCraft — Masterplan v1.0

> Status: Design phase. No implemented mod features or measured performance yet.

## Product vision
Original single-player survival RPG and living-world overhaul for Minecraft Java Edition, designed for integrated graphics and modest hardware. The core loop combines exploration, ecology, survival, technology, automation and magic. New worlds only for the initial release. Public open-source development under the repository's MIT license; third-party dependencies and assets retain their own licenses.

## Agreed requirements
- Separate mods in a shared repository; choose the technical platform based on compatibility. Use only foundational external libraries, not external content mods.
- Realistic visual direction, complete original Vanilla texture replacement, varied 32×32 and 64×64 textures, dynamic vegetation wind, efficient rain/puddles, enhanced sky, fully redesigned interfaces.
- Standard build height, varied biome sizes, natural broad rivers and valleys, deep oceans, species-appropriate trees, giant cave ecosystems, all existing Overworld biomes revised plus new ones, seasons with gameplay effects, natural vegetation growth, volcanoes/geysers/hot springs, frequent giant landscapes, unique ruins and temples.
- Rewrite relevant Vanilla creature AI: hunger, thirst, fatigue, fear, hunting, hierarchical groups, persistent memories, trust, individual personality, nest building, natural population dynamics, tactical combat/escape, peaceful/neutral fantasy creatures, individual animations.
- Mechanical, industrial, futuristic and robotic technology; progression from primitive tools to high-tech. Custom energy system with voltages, animated machines, large multiblocks, physical and digital storage, programmable autonomous robots, maintenance, programmable computers, industrial agriculture, balanced crafting.
- More challenging survival, complex RPG progression, optional quests and guidebook, new animated weapons/armor, technology and magic combined.
- Performance floor goal: 45 FPS on reference hardware, dynamic render distance, per-feature settings, mod distribution at most 5 GB.
- Out of initial scope: horror, vehicles, new dimensions, human NPC personality/civilization simulation. Existing villagers remain functional.

## Proposed platform (validate before locking)
Minecraft 1.21.1, Fabric, Java 21, Gradle/Loom, Mojang mappings, Blockbench. Fabric API, GeckoLib for animation; optional Sodium and Lithium for performance. Compatibility spike and benchmarks required before pinning dependencies. No claim that this is globally best or fastest without measurement.

## Module map
| Module | Responsibility |
|---|---|
| core | Shared APIs, scheduling, persistence, configuration, registries, profiling |
| terra | Terrain, biomes, hydrology, geology, structures, vegetation |
| atmosphere | Original asset pack, rendering, weather and season presentation |
| wildlife | Creature behavior, memory, perception, navigation, grouping, population and animation |
| industry | Materials, energy grids, machines, multiblocks, maintenance |
| automation | Virtual computers, storage networks, robots, production control |
| ascension | Skills, equipment, combat and magic |
| survival | Survival rules, guidebook and optional quests |
| interface | Menus, HUD, inventory, accessibility and diagnostics |

Core APIs must be versioned. Avoid circular dependencies; optional integrations activated through explicit capability checks. Client rendering and simulation separated. All features independently configurable where technically and gameplay-safe; removal of content mods from an existing save is not promised.

## Design direction
### Terra
Use standard Overworld height range; terrain generation must be seed-deterministic across chunk boundaries. Multi-scale climate, geology and terrain fields shape ranges, valleys and rivers. Generate expensive terrain once, not every tick. Design candidate biomes: redwood, alpine meadow, volcano, maple forest, tropical lagoon, glacier, underground mushroom forest, desert canyon, crystal caverns. Add structures with distinct exploration rewards.

### Atmosphere
Author original consistent 32/64 textures, variants and models; shared GPU-friendly animation/material data, distance-based quality and capped particles. Seasons affect gameplay while avoiding scans of every block on every tick. Texture replacement and rendering must remain compatible with the selected optimization stack; no mandatory external shader or ray tracing.

### Wildlife
Utility decisions plus state machines/limited action planning. Perception, needs, personality, memories, group goals and navigation separated. Persist bounded memories and individual identifiers with versioned schemas. Near creatures have full behavior; farther creatures use lower decision rates; unloaded regions are summarized statistically without loading chunks for full simulation. Limit pathfinding requests per tick, stagger evaluation, bound populations and memory. Block mutations only in loaded, valid regions. No network services or LLM requirement.

### Industry and automation
Stages: primitive -> mechanical -> steam -> electrical -> digital -> arcane. Networks use graph topology and cached updates, not per-machine full-grid scans. Model simplified voltage tiers, demand, buffering and loss; machine wear and temperature with meaningful maintenance. Industrial agriculture, physical/digital storage, production orders and robots. Virtual computer scripts must have instruction, memory and API budgets; no access to host filesystem, native processes or network.

### Ascension and survival
Skills in gathering, crafting, engineering, farming, combat, endurance, nature, magic and research. Unlock new mechanics without mandatory linear questing. Optional guidebook explains recipes/progression; magic integrates with machines. Aim for challenging but fair survival.

## Reference performance and quality gates
Reference: Ryzen 5 PRO 4650U, Radeon Vega 6, 16 GB dual-channel system RAM. Proposed Java heap: 6 GB. Initial tests at 1080p without external shader pack; test fallback resolution if necessary. Target >=45 FPS under representative conditions and 20 TPS with stable frame pacing. Track median and 1% lows, frame time, MSPT, heap/RSS, chunkgen latency, active entity counts and machine network loads. Establish baseline on clean vanilla and selected dependency stack. No FPS guarantee until hardware benchmarks.
- Performance/Balanced/Ultra profiles; dynamic render distance with hysteresis and a user-defined minimum.
- Deterministic saves, schema migrations, bounded queues and caches, no world access from unsafe background threads.
- Automated builds, tests, registry/content validation, texture/model reference and recipe validation, reproducible releases.
- Assets must be original or appropriately licensed with attribution where applicable; no redistributing original Minecraft assets.

## Roadmap (proposed)
| Version | Milestone |
|---|---|
| 0.0.1 | Foundation: build, registries, tests, profiling, configuration |
| 0.1.0 | Terrain and biome vertical slice |
| 0.2.0 | Atmosphere, textures and seasons |
| 0.3.0 | Wildlife AI and ecology |
| 0.4.0 | Mechanical/electrical industry |
| 0.5.0 | Automation and programmable computers |
| 0.6.0 | RPG, magic, survival progression |
| 0.7.0 | Interface and integration |
| 0.9.0 | Optimization, save/load, long-run and regression testing |
| 1.0.0 | First full release after acceptance gates |

Long-term illustrative targets, not commitments: 500–1000 blocks, 1000–2000 items, 30–50 new biomes, 40–80 new creatures, 80–150 machines, 20–40 multiblocks, 100+ structures, 4000–8000 texture variants, 500–1000 animations, 300–600 sound effects, 50–100 skills. Prioritize a small playable vertical slice before scaling content.

## Distribution
Use GitHub Releases for installable mod JARs and a pack manifest; source repository remains canonical. Later implement GitHub Actions for builds and test artifacts. Do not commit generated build outputs, worlds, credentials or large release binaries to regular Git history. Check hosting and release size limits if the asset budget grows.

## Next decision
Run the next detail questionnaire (Terra, Wildlife, Industry, graphics, RPG, or automation), then write the project foundation specification. Implementation is not started until the planning decisions are confirmed.
