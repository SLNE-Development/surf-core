package dev.slne.surf.core.core.client.util

/**
 * Plugins core-client compiles against (`compileOnly`) that not every platform installs. Paper
 * requires surf-punish and MiniPlaceholders; Velocity and Minestom may run without them. Code that
 * touches their classes checks here first: a missing class fails with [NoClassDefFoundError], an
 * [Error] that `catch (e: Exception)` does not stop.
 */
object OptionalDependencies {
    /** surf-punish's API (the AI moderation auto-mute). */
    val surfPunish: Boolean by lazy { isClassPresent("dev.slne.surf.punish.api.common.user.PunishmentUser") }

    /** MiniPlaceholders (placeholders in the tab list). */
    val miniPlaceholders: Boolean by lazy { isClassPresent("io.github.miniplaceholders.api.MiniPlaceholders") }

    /** Whether [className] can be loaded through [loader], without initializing it. */
    fun isClassPresent(
        className: String,
        loader: ClassLoader? = OptionalDependencies::class.java.classLoader,
    ): Boolean = try {
        Class.forName(className, false, loader)
        true
    } catch (_: ClassNotFoundException) {
        false
    } catch (_: LinkageError) {
        false
    }
}
