# JonaCraft

An ambitious, modular Minecraft survival RPG overhaul focused on realistic landscapes, living ecosystems, intelligent creatures, industrial technology, automation and magic — with performance on modest hardware as a core requirement.

**Status: Foundation / vertical-slice pre-alpha. Core, Terra material probe and Atmosphere rain splash compile/remap on Linux and Windows; Wildlife and Industry have JVM-only prototypes. Actual Minecraft startup and combined gameplay remain unverified. No playable gameplay release is available.**

## Planned modules
- **Core** — shared APIs and infrastructure
- **Terra** — terrain, biomes and exploration
- **Atmosphere** — visuals, weather and seasons
- **Wildlife** — creature intelligence and ecosystems
- **Industry** — machinery and electrical networks
- **Automation** — programmable computers, robots and storage
- **Ascension** — RPG progression and magic
- **Survival** — survival mechanics and optional quests
- **Interface** — custom HUD and menus

## Technical direction
Proposed baseline: Minecraft Java 1.21.1, Fabric, Java 21. Subject to compatibility and performance validation.

Initial scope: Singleplayer and new worlds. Target: 45+ FPS on Ryzen 5 PRO 4650U / Vega 6 reference hardware (not yet benchmarked).

## Documentation
- [Masterplan and development roadmap](docs/MASTERPLAN.md)
- [Technical foundation](docs/FOUNDATION.md)
- [Development backlog](docs/BACKLOG.md)
- [Terra — world generation design](docs/design/TERRA.md)
- [Terra — Overworld adapter gate](docs/design/TERRA_ADAPTER.md)
- [Wildlife — creature intelligence design](docs/design/WILDLIFE.md)
- [Industry — machinery and energy](docs/design/INDUSTRY.md)
- [Automation — computers, storage and robots](docs/design/AUTOMATION.md)
- [Atmosphere — seasons and visuals](docs/design/ATMOSPHERE.md)
- [Development status](docs/DEVELOPMENT_STATUS.md)
- [Build instructions](docs/BUILD.md)
- [Verification protocol](docs/VERIFICATION.md)
- [Platform compatibility evidence](docs/PLATFORM_COMPATIBILITY.md)

Further technical designs are in `docs/design/` as they are developed.

## Downloads
Playable builds will be published through GitHub Releases after implementation and testing. CI artifacts are development-only, not tested gameplay releases.

## License
[MIT](LICENSE). Third-party dependencies and assets retain their respective licenses.

JonaCraft is an independent fan project and is not affiliated with Mojang or Microsoft.

