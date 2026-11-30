package dev.slne.surf.core.tests.scenarios

import dev.slne.surf.core.tests.bot.Bot
import dev.slne.surf.core.tests.bot.DEFAULT_LOCALE
import dev.slne.surf.core.tests.dsl.Ctx
import dev.slne.surf.core.tests.dsl.Prefix
import dev.slne.surf.core.tests.dsl.scenario

private const val ENGLISH = "en_us"

/** Runs [block] with [bot] reporting [locale]; the bot is back on its default language afterwards. */
private fun <T> Ctx.withLocale(bot: Bot, locale: String, block: () -> T): T {
    bot.changeLocale(locale)
    sleep(800)
    try {
        return block()
    } finally {
        bot.changeLocale(DEFAULT_LOCALE)
        sleep(500)
    }
}

/** The options of `language:override` in the order a click in the settings menu cycles through them. */
private val OVERRIDES = listOf("AUTO", "DE", "EN")

/**
 * Sets `language:override` of [bot] to [value] (`AUTO`, `DE`, `EN`) by clicking it in `/settings`
 * → Allgemeines; the menu saves when it is closed.
 */
private fun Ctx.setLanguageOverride(bot: Bot, value: String) {
    val clicks = (OVERRIDES.indexOf(value) - OVERRIDES.indexOf(languageOverride(bot)) + OVERRIDES.size) % OVERRIDES.size
    if (clicks == 0) return

    val menu = openMenu(bot, "settings", "Einstellungen")
    bot.clickSlot(slotWith(menu, "Allgemeines"))
    val general = eventually(5000, "Kategorie Allgemeines") {
        bot.window?.takeIf { it.titleText.contains("Allgemein") && it.items.isNotEmpty() }
    }
    sleep(500)
    val slot = slotWith(general, "Sprache")
    repeat(clicks) {
        bot.clickSlot(slot)
        sleep(800)
    }
    bot.closeWindow()
    sleep(1500)
    check(languageOverride(bot) == value) { "language:override ist ${languageOverride(bot)}, erwartet $value" }
}

/** The value of `language:override` of [bot] in the database. */
private fun Ctx.languageOverride(bot: Bot): String =
    net.sql("""SELECT value FROM "surf-settings".settings_entries WHERE player_uuid = '${bot.uuid}' AND setting_name = 'language:override'""")
        .firstOrNull()?.firstOrNull()?.uppercase() ?: "AUTO"

/** Translations (docs/translations.md): client language, the language setting and live edits. */
fun registerI18n() {
    scenario("i18n-01", "Client-Sprache en/de bei Freundschaftsanfragen") {
        on(PAPER, admin, p1)
        resetFriends()
        withLocale(p1, ENGLISH) {
            val ma = admin.mark()
            val m = p1.run("friend add ${A}")
            val sent = p1.expect("You sent a friend request to ${A}", since = m, prefix = Prefix.Success)
            val received = admin.expect("Du hast eine Freundschaftsanfrage von ${P1} erhalten", since = ma)
            check(received.hovers.any { it.second.contains("anzunehmen") }) { "Hover nicht deutsch: ${received.hovers}" }
            check(sent.clicks.any { it.value.contains("friend revoke") }) { "Kein Zurückziehen-Button: „${sent.plain}“" }

            val mHelp = p1.run("friend")
            val help = p1.expect("Sends a friend request", since = mHelp)
            note("${P1} (en_us): „${sent.plain.trim()}“, Hilfe „${help.plain.lines().firstOrNull { it.contains("add") }?.trim()}“; ${A} (de_de): „${received.plain.trim()}“")
        }
        resetFriends()
    }

    scenario("i18n-02", "Einstellung language:override schlägt die Client-Sprache") {
        on(PAPER, p1)
        resetFriends()
        try {
            withLocale(p1, ENGLISH) {
                val auto = p1.run("friend list")
                p1.expect("You have no friends yet", since = auto)

                setLanguageOverride(p1, "DE")
                val de = p1.run("friend list")
                p1.expect("Du hast keine Freunde", since = de)
                note("en_us + Auto: englisch; en_us + Deutsch: „Du hast keine Freunde.“")
            }
            setLanguageOverride(p1, "EN")
            val en = p1.run("friend list")
            p1.expect("You have no friends yet", since = en)
            note("de_de + English: „You have no friends yet.“")
        } finally {
            setLanguageOverride(p1, "AUTO")
        }
    }

    scenario("i18n-03", "/surfcore i18n set ändert einen Text live auf allen Servern") {
        on(PAPER, admin)
        on(LOBBY, p1)
        resetFriends()
        val original = "<info-prefix/><info>You have no friends yet.</info>"
        val changed = "<info-prefix/><info>Still no friends here (live edit).</info>"
        try {
            withLocale(p1, ENGLISH) {
                val m = admin.run("surfcore i18n set en friends.list.empty $changed")
                admin.expect("friends.list.empty", since = m, prefix = Prefix.Success)
                sleep(1500)
                val lobby = p1.run("friend list")
                p1.expect("Still no friends here (live edit)", since = lobby)
                val mAdmin = admin.mark()
                admin.changeLocale(ENGLISH); sleep(800)
                admin.cmd("friend list")
                admin.expect("Still no friends here (live edit)", since = mAdmin)
                note("Nach /surfcore i18n set auf Paper zeigt Minestom (${P1}) und Paper (${A}) den neuen Text")
            }
        } finally {
            admin.changeLocale(DEFAULT_LOCALE)
            admin.cmd("surfcore i18n set en friends.list.empty $original")
            sleep(1000)
        }
    }

    scenario("i18n-04", "/surfcore i18n set lehnt fehlerhafte Texte und unbekannte Schlüssel ab") {
        on(PAPER, admin)
        val m = admin.run("surfcore i18n set en friends.does.not.exist Hallo")
        admin.expect("gibt es nicht", since = m, prefix = Prefix.Error)
        val m2 = admin.run("surfcore i18n set en friends.list.empty {broken")
        admin.expect("fehlerhaft", since = m2, prefix = Prefix.Error)
        note("unbekannter Schlüssel und kaputter Text werden abgelehnt")
    }
}
