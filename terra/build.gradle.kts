plugins {
    java
}
version = "0.1.0-alpha.1"
base.archivesName.set("jonacraft-terra-preview")
dependencies {
    implementation(project(path = ":core", configuration = "namedElements"))
}
java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}
tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
    options.encoding = "UTF-8"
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
tasks.check { dependsOn(terrainSelfTest) }
