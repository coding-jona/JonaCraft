plugins { java }
version = "0.4.0-alpha.1"
base.archivesName.set("jonacraft-industry-preview")
java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}
tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
    options.encoding = "UTF-8"
}
val previewSelfTest by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "Runs dependency-free industry prototype tests, not Minecraft gameplay."
    dependsOn(tasks.testClasses)
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("io.github.codingjona.jonacraft.industry.MillSelfTest")
}
tasks.check { dependsOn(previewSelfTest) }
