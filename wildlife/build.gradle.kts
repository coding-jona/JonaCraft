plugins { java }
version = "0.3.0-alpha.1"
base.archivesName.set("jonacraft-wildlife-preview")
java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}
tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
    options.encoding = "UTF-8"
}
val previewSelfTest by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "Runs dependency-free wildlife prototype tests, not Minecraft gameplay."
    dependsOn(tasks.testClasses)
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("io.github.codingjona.jonacraft.wildlife.WolfSelfTest")
}
val cadenceSelfTest by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "Checks pure distance cadence and path admission; not gameplay."
    dependsOn(tasks.testClasses)
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("io.github.codingjona.jonacraft.wildlife.WolfCadenceSelfTest")
}
tasks.check { dependsOn(previewSelfTest, cadenceSelfTest) }
