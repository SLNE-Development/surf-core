plugins {
    java
}

group = "dev.slne.surf.errordummy"
version = "1.0.0"

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

dependencies {
    // The Paper version of the test network (PAPER_VERSION / PAPER_BUILD in compose.yml).
    compileOnly("io.papermc.paper:paper-api:26.3.build.259-stable")
}

tasks.jar {
    archiveFileName = "surf-error-dummy.jar"
}
