package dev.slne.surf.core.launcher.server

import java.util.logging.LogManager

/**
 * Library log output (Redisson, Netty, surf-api) goes SLF4J -> java.util.logging (slf4j-jdk14 in
 * the jar) -> the console. JUL does not read `logging.properties` from the classpath by itself, so
 * the launcher loads its bundled one unless `-Djava.util.logging.config.file` points elsewhere.
 */
object LauncherLogging {
    private const val RESOURCE = "/logging.properties"

    fun install() {
        if (System.getProperty("java.util.logging.config.file") != null ||
            System.getProperty("java.util.logging.config.class") != null
        ) {
            return
        }

        runCatching {
            LauncherLogging::class.java.getResourceAsStream(RESOURCE)?.use { input ->
                LogManager.getLogManager().readConfiguration(input)
            }
        }.onFailure { launcherLog("Could not load $RESOURCE: ${it.message ?: it::class.simpleName}") }
    }
}
