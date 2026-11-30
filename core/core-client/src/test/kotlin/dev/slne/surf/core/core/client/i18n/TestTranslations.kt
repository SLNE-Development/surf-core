package dev.slne.surf.core.core.client.i18n

import dev.slne.surf.core.i18n.DefaultTranslations

/**
 * Fills [SurfTranslations] with the texts shipped in the jar, as a server does without a
 * microservice, for tests of code that renders translated messages.
 */
object TestTranslations {
    private val defaults by lazy { DefaultTranslations.load(javaClass.classLoader) }

    fun load() {
        SurfTranslations.bundle.replaceAll(defaults)
    }
}
