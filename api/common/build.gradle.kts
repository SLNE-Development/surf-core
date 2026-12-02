plugins {
    id("dev.slne.surf.api.gradle.core")
}

surfCoreApi {
    withSurfRedis()
}

dependencies {
    compileOnly(libs.mini.placeholders)
    // The public metrics and event API (dev.slne.surf.monitoring.api.SurfMonitoring), so plugins
    // compiling against surf-core's API can use it (docs/monitoring.md).
    api(projects.surfCoreMonitoring)
}

sourceSets.test {
    compileClasspath += sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().compileClasspath
}
