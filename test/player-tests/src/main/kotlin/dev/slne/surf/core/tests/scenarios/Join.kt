package dev.slne.surf.core.tests.scenarios

import dev.slne.surf.core.tests.dsl.scenario

/**
 * Join gates (docs/join-requirements.md): maintenance on the proxy, the vanilla whitelist and the
 * discord-link gate on Paper. All of them change network-wide state, so they run serially (global).
 */
fun registerJoin() {
    scenario("join-01", "Globaler Wartungsmodus sperrt den Login, Bypass kommt rein") {
        on(LOBBY, admin)
        quit(p1)
        admin.cmd("surfcorevelocity maintenance enable"); sleep(1500)
        try {
            val refused = runCatching { join(p1) }.exceptionOrNull()?.message
                ?: bad("${P1} konnte trotz globalem Wartungsmodus joinen")
            check(refused.contains("WARTUNGSMODUS")) { "${P1} abgewiesen, aber mit anderem Grund: $refused" }
            note("${P1} abgewiesen: „${refused.substringAfter("could not join: ").trim().take(80)}“")

            check(isOnline(admin)) { "${A} (Bypass) wurde entfernt" }
            val status = admin.run("surfcorevelocity maintenance status")
            admin.expect("Der globale Wartungsmodus ist derzeit", "aktiviert", since = status)
        } finally {
            admin.cmd("surfcorevelocity maintenance disable"); sleep(1500)
        }

        join(p1)
        note("nach disable joint ${P1} wieder")
    }

    scenario("join-02", "Server-Wartung sperrt den Wechsel, Spieler bleibt auf seinem Server") {
        on(LOBBY, admin, p1)
        admin.cmd("surfcorevelocity maintenance server enable $PAPER"); sleep(1500)
        try {
            val m = p1.run("server $PAPER")
            p1.expect("WARTUNGSMODUS", since = m, timeout = 8000)
            sleep(1000)
            check(isOnline(p1)) { "${P1} wurde getrennt statt auf der Lobby zu bleiben" }
            note("${P1} bleibt auf der Lobby und bekommt den Wartungsgrund")
        } finally {
            val d = admin.run("surfcorevelocity maintenance server disable $PAPER")
            admin.expect("Wartungsmodus für den Server $PAPER wurde deaktiviert", since = d)
            sleep(1500)
        }

        on(PAPER, p1)
        note("nach server disable wechselt ${P1} nach $PAPER")
    }

    scenario("join-03", "Vanilla-Whitelist sperrt den Wechsel auf Paper") {
        on(LOBBY, p1)
        net.console(PAPER, "whitelist on", 1000)
        try {
            val m = p1.run("server $PAPER")
            p1.expect("WHITELIST", since = m, timeout = 8000)
            check(isOnline(p1)) { "${P1} wurde getrennt statt auf der Lobby zu bleiben" }
            note("${P1} abgewiesen (Whitelist), bleibt auf der Lobby")
        } finally {
            net.console(PAPER, "whitelist off", 1000)
        }

        on(PAPER, p1)
        note("nach whitelist off wechselt ${P1} nach $PAPER")
    }

    scenario("join-04", "discord-link sperrt Spieler ohne verknüpften Discord Account") {
        on(PAPER, admin); on(LOBBY, p1)
        val enabled = admin.run("surfcore discord-link enable")
        admin.expect("discord-link.enabled", "server:$PAPER", since = enabled)
        // the store announces the change; wait until this server applied it
        eventually(8000, "discord-link aktiv auf $PAPER") {
            val status = admin.run("surfcore discord-link status")
            admin.await(2000, status) { it.plain.contains("Discord-Verknüpfung auf diesem Server: verlangt") }
        }
        try {
            val m = p1.run("server $PAPER")
            p1.expect("DISCORD ACCOUNT NICHT VERKNÜPFT", since = m, timeout = 10000)
            check(isOnline(p1)) { "${P1} wurde getrennt statt auf der Lobby zu bleiben" }
            note("${P1} (kein Link) abgewiesen; ${A} (Bypass) bleibt auf $PAPER")
        } finally {
            admin.cmd("surfcore discord-link disable"); sleep(2500)
        }

        on(PAPER, p1)
        note("nach disable wechselt ${P1} nach $PAPER")
    }

    scenario("join-05", "Beitrittsbedingungen werden aufgelistet") {
        on(PAPER, admin)
        val paper = admin.run("surfcore join requirements")
        val list = admin.expect("Beitrittsbedingungen dieses Servers", since = paper)
        for (id in listOf("whitelist", "max-players", "restart", "discord-link")) {
            check(list.plain.contains(id)) { "Paper listet $id nicht: ${list.plain.trim()}" }
        }
        val proxy = admin.run("surfcorevelocity join requirements")
        admin.expect("maintenance", since = proxy)
        note("Paper: „${list.plain.substringAfter(": ").trim()}“; Proxy: maintenance")
    }
}
