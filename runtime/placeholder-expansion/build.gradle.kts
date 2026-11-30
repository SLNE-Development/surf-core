plugins {
    id("dev.slne.surf.api.gradle.core")
}

dependencies {
    compileOnly(projects.surfCoreApiCommon)
    compileOnly(libs.mini.placeholders)
}
