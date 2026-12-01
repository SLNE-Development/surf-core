package dev.slne.surf.monitoring

/**
 * What the host process tells monitoring about itself (the SPI of this module). surf-core
 * implements it once per platform plugin and in its microservice.
 *
 * The values are read once, at [MonitoringRuntime.install]: they become the labels of every log
 * line and the common tags of every metric.
 */
interface MonitoringHost {
    /** `paper`, `velocity`, `minestom`, `microservice`, … */
    val platform: String

    /** The name of this server or service. */
    val server: String

    /** The group of servers it belongs to (`lobby`, `survival`, …). */
    val category: String

    /** The host's version (metric `<prefix>_build{version}`). */
    val version: String get() = "unknown"

    /** Prefix of the environment variables (`SURF_CORE_` → `SURF_CORE_LOKI_URL`). */
    val envPrefix: String get() = MonitoringEnvironment.DEFAULT_PREFIX

    /** Prefix of the host's own metrics in Micrometer notation (`surf.core` → `surf_core_…`). */
    val metricPrefix: String get() = "surf"
}
