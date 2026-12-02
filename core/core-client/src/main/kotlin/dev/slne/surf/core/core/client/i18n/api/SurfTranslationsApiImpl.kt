package dev.slne.surf.core.core.client.i18n.api

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.i18n.SurfTranslationsApi
import dev.slne.surf.core.api.i18n.TranslationRegistration
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.i18n.Languages
import java.util.*
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component

/** The [SurfTranslationsApi] of every client platform, backed by [SurfTranslations]. */
@AutoService(SurfTranslationsApi::class)
class SurfTranslationsApiImpl : SurfTranslationsApi {
    override fun registerTranslations(namespace: String, classLoader: ClassLoader): TranslationRegistration =
        SurfTranslations.register(namespace, classLoader)

    override fun registeredNamespaces(): Set<String> = SurfTranslations.registeredNamespaces()

    override val languages: List<String> get() = Languages.SUPPORTED

    override fun language(audience: Audience): String = audience.language()

    override fun language(uuid: UUID): String = SurfTranslations.language(uuid)

    override fun translate(audience: Audience, key: String, vararg placeholders: Pair<String, Any?>): Component =
        audience.translate(key, *placeholders)

    override fun translate(uuid: UUID, key: String, vararg placeholders: Pair<String, Any?>): Component =
        SurfTranslations.translate(uuid, key, *placeholders)

    override fun translate(language: String, key: String, vararg placeholders: Pair<String, Any?>): Component =
        SurfTranslations.translate(language, key, *placeholders)
}
