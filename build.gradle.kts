import net.minecrell.pluginyml.paper.PaperPluginDescription

plugins {
    java
    `java-library`
    `maven-publish`
    id("net.linguica.maven-settings") version "0.5"
    id("com.github.johnrengelman.shadow") version "8.1.1"
    id("net.minecrell.plugin-yml.paper") version "0.6.0"
}

repositories {
    mavenLocal()
    mavenCentral()

    maven("https://repo.slne.dev/repository/maven-public/") { name = "maven-public" }
    maven("https://repo.slne.dev/repository/maven-snapshots/") { name = "maven-snapshots" }
    maven("https://repo.slne.dev/repository/maven-proxy/") { name = "maven-proxy" }
}

configurations.all {
    // Check for updates every build
    resolutionStrategy.cacheChangingModulesFor(0, TimeUnit.SECONDS)
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21-R0.1-SNAPSHOT")
    compileOnly("com.velocitypowered:velocity-api:3.3.0-SNAPSHOT")

    compileOnly("dev.slne.surf:surf-api-bukkit-api:1.21+") {
        isChanging = true
    }
}

group = "dev.slne.surf.commandcontrol"
version = "1.21-3.0.0-SNAPSHOT"
description = "surf-commandcontrol"

tasks {
    java {
        toolchain {
            languageVersion.set(JavaLanguageVersion.of(21))
        }
    }
//    withSourcesJar()
//    withJavadocJar()
}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
        }
    }
    repositories {
        maven("https://repo.slne.dev/repository/maven-snapshots/") { name = "maven-snapshots" }
    }
}

tasks {
    compileJava {
        options.encoding = Charsets.UTF_8.name()
        options.compilerArgs.add("-parameters")
    }
    javadoc {
        options.encoding = Charsets.UTF_8.name()
    }
}

paper {
    main = "dev.slne.commandcontrol.bukkit.BukkitMain"
    loader = "dev.slne.commandcontrol.bukkit.BukkitLoader"
    bootstrapper = "dev.slne.commandcontrol.bukkit.BukkitBootstrapper"
    apiVersion = "1.21"
    foliaSupported = true

    authors = listOf("twisti", "SLNE Dev Team")

    serverDependencies {
        register("surf-bukkit-api") {
            required = true
            load = PaperPluginDescription.RelativeLoadOrder.BEFORE
        }
    }
}
