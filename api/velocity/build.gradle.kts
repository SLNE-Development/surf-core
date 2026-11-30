plugins {
    id("dev.slne.surf.api.gradle.velocity")
}

dependencies {
    api(projects.surfCoreApiCommon)

    compileOnly(libs.luckperms.api)
}
