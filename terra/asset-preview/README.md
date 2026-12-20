# Original forest material studies

Created for JonaCraft on 2026-12-19 using the original procedural Java source `terra/src/test/java/io/github/codingjona/jonacraft/terra/ForestTextures.java`. No Minecraft or third-party texture files were read, modified or redistributed. These original assets follow the existing project MIT license. They are test studies, not resources in a playable mod.

| Asset | Dimensions | Purpose | SHA-256 (checked-in PNG) |
|---|---|---|---|
| bark.png | 32×32 RGBA | warm longitudinal tree-bark material | b4ebc28d40eafdd21a3e2170046fb6abbe2ed2be78fd582725a68102da3af4b3 |
| foliage.png | 32×32 RGBA | deep green leaf-canopy material (opaque study) | 076b4afe4104bd3ef3472fc25e37a5c7c20462a557b856251f7d47bc04afb0c6 |
| ground.png | 32×32 RGBA | forest soil/litter material | 8f626be40274fb0bf34519e6549c0480d8d09d2016bfbf0c4d3b99884901727e |

Generate into an empty directory after compiling test classes: `java -Djava.awt.headless=true -cp terra/build/classes/java/test io.github.codingjona.jonacraft.terra.ForestTextures path/to/empty/output`. It refuses to overwrite a file. PNG bytes may vary with encoder implementations; the tests compare every decoded pixel, require opacity and verify periodic wrapping. Visual in-game checks, cutout foliage and model binding are pending.
