plugins {
    id("fabric-loom")
}
version = "0.1.0-alpha.2"
base.archivesName.set("jonacraft-terra")
dependencies {
    implementation(project(path = ":core", configuration = "namedElements"))
    minecraft("com.mojang:minecraft:${property("minecraft_version")}")
    mappings(loom.officialMojangMappings())
    modImplementation("net.fabricmc:fabric-loader:${property("loader_version")}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${property("fabric_api_version")}")
}
java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
    withSourcesJar()
}
tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
    options.encoding = "UTF-8"
}
tasks.processResources {
    inputs.property("version", project.version)
    filesMatching("fabric.mod.json") {
        expand("version" to project.version)
    }
    // Package the exact original, tested studies without duplicating PNGs in Git.
    from("asset-preview") {
        include("bark.png", "foliage.png", "ground.png")
        into("assets/jonacraft_terra/textures/block")
    }
}
tasks.jar {
    from(rootProject.file("LICENSE")) { rename { "LICENSE_JonaCraft" } }
}
val terrainSelfTest by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "Runs deterministic preview sampler tests (not Minecraft world generation)."
    dependsOn(tasks.testClasses)
    classpath = sourceSets["test"].runtimeClasspath
    systemProperty("jonacraft.assetPreview", layout.projectDirectory.dir("asset-preview").asFile.absolutePath)
    systemProperty("java.awt.headless", "true")
    mainClass.set("io.github.codingjona.jonacraft.terra.TerrainSelfTest")
}
val terraResourceCheck by tasks.registering {
    group = "verification"
    description = "Checks Terra's packaged original assets, model chains, loot and translations."
    dependsOn(tasks.processResources)
    val processed = layout.buildDirectory.dir("resources/main")
    inputs.dir(processed)
    doLast {
        val root = processed.get().asFile
        val namespace = "jonacraft_terra"
        fun json(path: String): Map<*, *> = groovy.json.JsonSlurper().parse(root.resolve(path)) as Map<*, *>
        val metadata = json("fabric.mod.json")
        check(metadata["id"] == namespace)
        check(metadata["version"] == project.version.toString())
        val mapping = mapOf("forest_bark" to "bark", "forest_foliage" to "foliage", "forest_ground" to "ground")
        val english = json("assets/$namespace/lang/en_us.json")
        val german = json("assets/$namespace/lang/de_de.json")
        for ((id, texture) in mapping) {
            val model = "$namespace:block/$id"
            val states = json("assets/$namespace/blockstates/$id.json")["variants"] as Map<*, *>
            check((states[""] as Map<*, *>)["model"] == model)
            val block = json("assets/$namespace/models/block/$id.json")
            check(block["parent"] == "minecraft:block/cube_all")
            check((block["textures"] as Map<*, *>)["all"] == "$namespace:block/$texture")
            check(json("assets/$namespace/models/item/$id.json")["parent"] == model)
            val loot = json("data/$namespace/loot_table/blocks/$id.json")
            val pool = (loot["pools"] as List<*>).single() as Map<*, *>
            val entry = (pool["entries"] as List<*>).single() as Map<*, *>
            check(entry["name"] == "$namespace:$id")
            check(english["block.$namespace.$id"] is String && german["block.$namespace.$id"] is String)
            val original = project.file("asset-preview/$texture.png")
            check(root.resolve("assets/$namespace/textures/block/$texture.png").readBytes().contentEquals(original.readBytes()))
        }
        println("Terra resource check passed: 3 original materials, blockstates, models, loot and translations")
    }
}
tasks.check { dependsOn(terrainSelfTest, terraResourceCheck) }
