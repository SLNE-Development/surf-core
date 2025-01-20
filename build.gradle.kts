plugins {
    id("dev.slne.surf.surfapi.gradle.paper-plugin") version "1.21.4+"
}

configurations.all {
    // Check for updates every build
    resolutionStrategy.cacheChangingModulesFor(0, TimeUnit.SECONDS)
}

surfPaperPluginApi { // name changes depending on the plugin type
    mainClass("dev.slne.commandcontrol.bukkit.BukkitMain") // required
    generateLibraryLoader(false)
    authors.add("twisti, SLNE Dev Team")
}


group = "dev.slne.surf.commandcontrol"
version = "1.21.4-3.0.0-SNAPSHOT"
description = "surf-commandcontrol"

tasks {
    java {
        toolchain {
            languageVersion.set(JavaLanguageVersion.of(21))
        }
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


