plugins {
    id("dev.slne.surf.surfapi.gradle.paper-plugin")
}

dependencies {
    api(project(":surf-commandcontrol-core"))
}

surfPaperPluginApi {
    mainClass("dev.slne.surf.commandcontrol.paper.CommandControlPaper")
    authors.add("twisti, SLNE Dev Team")
    generateLibraryLoader(false)
    foliaSupported(true)
}