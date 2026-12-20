plugins { id("fabric-loom") }
version = "0.2.0-alpha.1"
base.archivesName.set("jonacraft-atmosphere")
loom {
    splitEnvironmentSourceSets()
    mods {
        create("jonacraft_atmosphere") {
            sourceSet(sourceSets["main"])
            sourceSet(sourceSets["client"])
        }
    }
}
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
    filesMatching("fabric.mod.json") { expand("version" to project.version) }
}
tasks.jar {
    from(rootProject.file("LICENSE")) { rename { "LICENSE_JonaCraft" } }
}
val effectSelfTest by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "Checks the pure client effect budget; not a Minecraft render test."
    dependsOn(tasks.testClasses)
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("io.github.codingjona.jonacraft.atmosphere.SplashSelfTest")
}
tasks.check { dependsOn(effectSelfTest) }
