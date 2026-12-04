package dev.slne.surf.core.core.client.util

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OptionalDependenciesTest {
    @Test
    fun `a class on the class path is present`() {
        assertTrue(OptionalDependencies.isClassPresent("java.lang.String"))
    }

    @Test
    fun `a missing plugin is reported instead of thrown`() {
        assertFalse(OptionalDependencies.isClassPresent("dev.slne.surf.punish.api.common.user.DoesNotExist"))
    }

    @Test
    fun `a class loader without the plugin does not see it`() {
        val platformOnly = ClassLoader.getPlatformClassLoader()

        assertFalse(
            OptionalDependencies.isClassPresent("io.github.miniplaceholders.api.MiniPlaceholders", platformOnly)
        )
        assertTrue(OptionalDependencies.isClassPresent("java.lang.String", platformOnly))
    }
}
