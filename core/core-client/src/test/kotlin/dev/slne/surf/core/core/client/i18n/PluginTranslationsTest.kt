package dev.slne.surf.core.core.client.i18n

import dev.slne.surf.core.api.i18n.SurfTranslationsApi
import dev.slne.surf.core.api.i18n.TranslationRegistration
import dev.slne.surf.core.core.common.i18n.rpc.TranslationSeedResult
import dev.slne.surf.core.core.common.i18n.rpc.TranslationSetResult
import dev.slne.surf.core.core.common.i18n.rpc.TranslationsRpcService
import dev.slne.surf.core.i18n.TranslationFiles
import java.net.URLClassLoader
import java.util.*
import kotlinx.coroutines.runBlocking
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.identity.Identity
import net.kyori.adventure.pointer.Pointers
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * A plugin's own texts (`docs/translations.md`, "Texts of other plugins"): the stand-in plugin
 * ships `i18n/demo/{de,en}.yml` in `src/test/resources/demo-plugin` and is read through a class
 * loader of its own, like a plugin jar.
 */
class PluginTranslationsTest {

    private val pluginClassLoader =
        URLClassLoader(arrayOf(javaClass.classLoader.getResource("demo-plugin/")!!), null)

    private val plain = PlainTextComponentSerializer.plainText()

    /** A player whose client reports [locale]. */
    private class TestPlayer(locale: Locale) : Audience {
        val messages = mutableListOf<Component>()
        private val pointers = Pointers.builder().withStatic(Identity.LOCALE, locale).build()
        override fun pointers(): Pointers = pointers
        override fun sendMessage(message: Component) {
            messages += message
        }
    }

    /** The microservice: the table `translations` in memory, with the seeding rules. */
    private class FakeMicroservice : TranslationsRpcService {
        data class Row(val text: String, val edited: Boolean)

        val rows = linkedMapOf<Pair<String, String>, Row>()
        val seeded = mutableListOf<String>()

        override suspend fun findAllTranslations() = reachable().let { _ ->
            rows.entries.groupBy({ it.key.first }, { it.key.second to it.value.text }).mapValues { it.value.toMap() }
        }

        override suspend fun findTranslations(language: String, keys: List<String>) = reachable().let { _ ->
            rows.filterKeys { it.first == language && (keys.isEmpty() || it.second in keys) }
                .entries.associate { it.key.second to it.value.text }
        }

        override suspend fun setTranslation(language: String, key: String, text: String): TranslationSetResult {
            if (rows.keys.none { it.second == key }) return TranslationSetResult(TranslationSetResult.Status.UNKNOWN_KEY)
            rows[language to key] = Row(text, edited = true)
            return TranslationSetResult(TranslationSetResult.Status.STORED)
        }

        /** Whether the microservice is down: every call fails like a timed out RPC. */
        var down = false

        private fun reachable() {
            if (down) throw IllegalStateException("microservice unreachable")
        }

        override suspend fun seedDefaults(namespace: String, texts: Map<String, Map<String, String>>): TranslationSeedResult {
            reachable()
            seeded += namespace
            var inserted = 0
            var refreshed = 0
            for ((language, keys) in texts) for ((key, text) in keys) {
                val row = rows[language to key]
                when {
                    row == null -> inserted++.also { rows[language to key] = Row(text, edited = false) }
                    !row.edited && row.text != text -> refreshed++.also { rows[language to key] = Row(text, edited = false) }
                }
            }
            return TranslationSeedResult(TranslationSeedResult.Status.SEEDED, inserted, refreshed)
        }

        override suspend fun announceReload() = rows.size
    }

    private val microservice = FakeMicroservice()

    @BeforeEach
    fun setUp() {
        TestTranslations.load()
        SurfTranslations.rpcOverride = microservice
    }

    @AfterEach
    fun tearDown() {
        // forget what this test's microservice served: a full reload of each language from an empty table
        microservice.rows.clear()
        runBlocking { listOf("de", "en").forEach { SurfTranslations.reload(it, emptyList()) } }
        SurfTranslations.rpcOverride = null
        SurfTranslations.unregister("demo")
        TestTranslations.load()
    }

    @Test
    fun `a registered bundle renders in the player's language`() {
        val registration = SurfTranslationsApi.registerTranslations("demo", pluginClassLoader)
        assertEquals(TranslationRegistration.Registered("demo", 5, emptyList()), registration)

        val german = TestPlayer(Locale.GERMANY)
        val english = TestPlayer(Locale.US)

        val germanText = plain.serialize(SurfTranslationsApi.translate(german, "demo.hello", "player" to "Steve"))
        val englishText = plain.serialize(SurfTranslationsApi.translate(english, "demo.hello", "player" to "Steve"))
        assertTrue(germanText.endsWith("Hallo Steve!"), germanText)
        assertTrue(englishText.endsWith("Hello Steve!"), englishText)
        assertEquals("de", SurfTranslationsApi.language(german))
        assertEquals("en", SurfTranslationsApi.language(english))

        SurfTranslationsApi.sendTranslated(english, "demo.coins", "count" to 1)
        SurfTranslationsApi.sendTranslated(english, "de", "demo.coins", "count" to 3)
        assertEquals(listOf("You have 1 coin.", "Du hast 3 Münzen."), english.messages.map(plain::serialize))

        assertEquals("Demo menu", plain.serialize(SurfTranslationsApi.translate("en", "demo.menu.title")))
        assertTrue("demo" in SurfTranslationsApi.registeredNamespaces())
    }

    @Test
    fun `component placeholders keep their click events`() {
        SurfTranslationsApi.registerTranslations("demo", pluginClassLoader)
        val click = ClickEvent.runCommand("/demo accept")
        val button = SurfTranslationsApi.translate("en", "demo.offer-button").clickEvent(click)

        val offer = SurfTranslationsApi.translate("en", "demo.offer", "button" to button)

        assertEquals("Offer: [Accept]", plain.serialize(offer))
        assertTrue(offer.containsClick(click), offer.toString())
    }

    @Test
    fun `registration is idempotent and refuses foreign namespaces`() {
        SurfTranslationsApi.registerTranslations("demo", pluginClassLoader)
        assertInstanceOf(TranslationRegistration.Registered::class.java, SurfTranslationsApi.registerTranslations("demo", pluginClassLoader))

        assertEquals(TranslationRegistration.ReservedNamespace("friends"), SurfTranslationsApi.registerTranslations("friends", pluginClassLoader))
        assertEquals(TranslationRegistration.InvalidNamespace("Demo"), SurfTranslationsApi.registerTranslations("Demo", pluginClassLoader))
        assertEquals(TranslationRegistration.NoTexts("other"), SurfTranslationsApi.registerTranslations("other", pluginClassLoader))
    }

    @Test
    fun `defaults are seeded and a live edit applies`() = runBlocking {
        SurfTranslationsApi.registerTranslations("demo", pluginClassLoader)
        SurfTranslations.seed("demo")
        assertEquals(listOf("demo"), microservice.seeded)
        assertEquals(10, microservice.rows.size)

        // /surfcore i18n set en demo.hello …, then the `translation` change every server follows
        I18nAdminCommands.set("en", "en", "demo.hello", "<info>Hey {player}, welcome back!</info>")
        assertTrue(microservice.rows.getValue("en" to "demo.hello").edited)
        SurfTranslations.reload("en", listOf("demo.hello"))

        val english = TestPlayer(Locale.UK)
        assertEquals("Hey Alex, welcome back!", plain.serialize(SurfTranslationsApi.translate(english, "demo.hello", "player" to "Alex")))

        // a restart seeds again: the edited text stays
        SurfTranslations.seed("demo")
        assertEquals("Hey Alex, welcome back!", plain.serialize(SurfTranslationsApi.translate(english, "demo.hello", "player" to "Alex")))
    }

    @Test
    fun `a seed that failed is tried again`() = runBlocking {
        SurfTranslationsApi.registerTranslations("demo", pluginClassLoader)
        microservice.down = true
        SurfTranslations.seed("demo")
        assertEquals(emptyList<String>(), microservice.seeded)

        // still down: nothing seeded, still pending
        SurfTranslations.retry()
        assertEquals(emptyList<String>(), microservice.seeded)

        microservice.down = false
        SurfTranslations.retry()
        assertEquals(listOf("demo"), microservice.seeded)

        // seeded once, not again
        SurfTranslations.retry()
        assertEquals(listOf("demo"), microservice.seeded)
    }

    @Test
    fun `the demo bundle passes the check plugins run in their tests`() {
        assertEquals(emptyList<String>(), TranslationFiles.problems(listOf("demo"), pluginClassLoader))
    }

    private fun Component.containsClick(click: ClickEvent<*>): Boolean =
        clickEvent() == click || children().any { it.containsClick(click) }
}
