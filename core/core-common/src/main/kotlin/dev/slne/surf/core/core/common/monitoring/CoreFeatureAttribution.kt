package dev.slne.surf.core.core.common.monitoring

/**
 * surf-core's answer to the error reporter's `featureOf` (docs/error-reporting.md): the feature a
 * class belongs to, from its package (`dev.slne.surf.core.<layer>.<feature>.…`).
 */
object CoreFeatureAttribution {
    private const val SURF_CORE_PACKAGE = "dev.slne.surf.core."
    private const val SURF_CORE_LIBS = "dev.slne.surf.core.libs."
    private val PLATFORMS = setOf("paper", "velocity", "minestom")

    /**
     * The surf-core feature [className] belongs to, `null` for classes outside surf-core, in its
     * relocated libraries or directly in a layer package.
     */
    fun featureOf(className: String): String? {
        if (!className.startsWith(SURF_CORE_PACKAGE) || className.startsWith(SURF_CORE_LIBS)) return null
        val segments = className.removePrefix(SURF_CORE_PACKAGE).split('.')
        var index = 0
        when (segments.getOrNull(index)) {
            "api" -> {
                index++
                if (segments.getOrNull(index) in PLATFORMS) index++
            }

            "core" -> {
                index++
                if (segments.getOrNull(index) == "common" || segments.getOrNull(index) == "client") index++
            }

            in PLATFORMS, "microservice", "launcher" -> index++
            else -> return null
        }
        val candidate = segments.getOrNull(index) ?: return null
        // The last segment is the class itself; a feature is a package.
        if (index == segments.lastIndex || candidate.firstOrNull()?.isLowerCase() != true) return null
        return candidate
    }
}
