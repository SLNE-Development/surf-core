plugins {
    id("dev.slne.surf.api.gradle.paper-plugin")
}

dependencies {
    api(projects.surfCommandcontrolCore)
}

surfPaperPluginApi {
    mainClass("dev.slne.surf.commandcontrol.paper.CommandControlPaper")
    authors.add("twisti, SLNE Dev Team")
}