# Gradle Wrapper 8.8
The wrapper JAR and startup scripts are unmodified from the Gradle project's official v8.8.0 tag:
https://github.com/gradle/gradle/tree/v8.8.0
They are third-party Apache-2.0 files; the JAR contains its license, copied here for convenient reference. JonaCraft itself remains MIT.

Verified SHA-256 for gradle-wrapper.jar:
cb0da6751c2b753a16ac168bb354870ebb1e162e9083f116729cec9c781156b8

Pinned binary distribution SHA-256:
a4b4158601f8636cdeeab09bd76afb640030bb5b144aafe261a5e8af027dc612

Both checksums were compared with the official release table:
https://gradle.org/release-checksums/
The local wrapper JAR matched its published hash before committing; the wrapper checks the distribution on download. CI setup-gradle validates wrapper JARs.
