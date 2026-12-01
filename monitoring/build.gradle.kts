plugins {
    id("dev.slne.surf.api.gradle.core")
}

/*
 * Logs to Loki, Prometheus metrics, error reporting to Sentry/GlitchTip and the public metrics API
 * (docs/monitoring.md, docs/error-reporting.md). Self-contained: no surf-core dependency, the host
 * (surf-core's platforms and microservice) describes itself through the `Setup` classes. Meant to
 * move to surf-api unchanged.
 */
dependencies {
    // Shaded into every surf-core plugin jar and the microservice and relocated there to
    // dev.slne.surf.core.libs.* (root build script), so they cannot clash with another plugin's copy.
    api(libs.sentry)
    api(libs.micrometer.core)
    api(libs.micrometer.registry.prometheus)

    // The capture and Loki appenders hook into the server's Log4j2; every platform ships log4j-core.
    compileOnly(libs.log4j.core)
    testImplementation(libs.log4j.core)
}

sourceSets.test {
    compileClasspath += sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().compileClasspath
}
