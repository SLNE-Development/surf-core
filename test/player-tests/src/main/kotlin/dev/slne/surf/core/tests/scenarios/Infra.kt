package dev.slne.surf.core.tests.scenarios

import dev.slne.surf.core.tests.dsl.Ctx
import dev.slne.surf.core.tests.dsl.scenario

private fun Ctx.errorLines(service: String, filter: (String) -> Boolean = { true }): List<String> =
    net.logsOfCurrentRun(service).lines().filter { l ->
        (l.contains("Exception") || l.contains("SEVERE") || l.contains(" ERROR") || l.contains("ERROR]")) && l.contains("dev.slne.surf.core") && filter(l)
    }

private fun Ctx.tables(schema: String) =
    net.sql("""SELECT table_name FROM information_schema.tables WHERE table_schema = '$schema'""").map { it[0] }.toSet()

private fun schema(id: String, schema: String, vararg expected: String) = scenario(id, "Schema $schema") {
    val t = tables(schema)
    val missing = expected.filter { it !in t }
    check(missing.isEmpty()) { "Schema $schema: fehlend $missing, vorhanden $t" }
    note("\"$schema\": ${t.sorted()}")
}

fun registerInfra() {
    scenario("infra-01", "Paper-Plugin startet") {
        val log = net.logsOfCurrentRun("paper")
        check(log.contains("surf-core-paper", true) || log.contains("SurfPlayer", true)) { "Kein surf-core-paper im Log" }
        val errs = errorLines("paper")
        check(errs.isEmpty()) { "Fehlerzeilen: ${errs.take(3)}" }
        on(PAPER, admin)
        note(helpContains(admin, "surfcore", "settings", "playtime", "vanish", "chat", "clan", "contentcreator", "nametag", "tab", "minimap", "queue"))
        note("surf-core-paper geladen, keine Exception/SEVERE mit dev.slne.surf.core seit dem Start")
    }
    scenario("infra-02", "Velocity-Plugin startet") {
        val errs = errorLines("velocity")
        check(net.logsOfCurrentRun("velocity").contains("surf-core-velocity", true)) { "Kein surf-core-velocity im Velocity-Log" }
        check(errs.isEmpty()) { "Fehlerzeilen: ${errs.take(3)}" }
        on(LOBBY, admin)
        note(helpContains(admin, "surfcorevelocity", "settings", "clan", "connection", "queue"))
        note("surf-core-velocity geladen, keine Exception mit dev.slne.surf.core")
    }
    scenario("infra-03", "Minestom-Plugin startet") {
        val errs = errorLines("minestom")
        check(errs.isEmpty()) { "Fehlerzeilen: ${errs.take(3)}" }
        on(LOBBY, admin)
        val list = helpContains(admin, "surfcore", "settings", "playtime", "chat", "clan", "contentcreator", "nametag", "tab", "minimap", "queue")
        if (list.contains("vanish")) bad("Minestom listet vanish: $list")
        note(list)
        note("Keine Exception mit dev.slne.surf.core im Minestom-Log seit dem Start")
    }
    scenario("infra-04", "Microservice startet") {
        val log = net.logsOfCurrentRun("microservice")
        val traces = log.lines().filter { it.trimStart().startsWith("at ") || it.contains("Exception") }
        val causes = log.lines().filter { it.contains("Caused by") }.map { it.trim().take(200) }.distinct()
        check(traces.isEmpty()) { "Stacktrace seit Start: ${causes.ifEmpty { traces.take(2) }}" }
        check(log.contains("Microservice started successfully")) { "Kein „Microservice started successfully“ im Log" }
        note("„Microservice started successfully“, kein Stacktrace seit dem Start")
    }
    schema("infra-04b", "surf-core", "surf_players", "surf_player_name_history", "surf_player_ip_address_history", "surf_player_textures_history", "surf_player_errros")
    schema("infra-05", "surf-chat", "chat_functionalities", "chat_histories", "chat_ignorelist_entries", "chat_moderations")
    schema("infra-06", "surf-clan", "clan_clans", "clan_members", "clan_players", "clan_invites")
    schema("infra-07", "surf-friends", "friend_requests", "friendships", "friend_request_cooldowns")
    schema("infra-08", "surf-settings", "settings_settings", "settings_entries")
    schema("infra-09", "surf-playtime", "playtime_sessions", "playtime_streaks", "playtime_streak_pauses")
    schema("infra-10", "surf-shrieker", "shrieker_reports", "shrieker_data", "shrieker_bans")
    scenario("infra-11", "Tabelle public.account") {
        check("account" in tables("public")) { "public.account fehlt" }
        note("public.account vorhanden")
    }
    scenario("infra-12", "Standard-Settings registriert") {
        val rows = net.sql("""SELECT name, default_value FROM "surf-settings".settings_settings ORDER BY name""")
        val names = rows.map { it[0] }
        note("${rows.size} Einstellungen: ${rows.joinToString { "${it[0]}(${it[1]})" }}")
        if ("friend:requests" !in names) bad("friend:requests fehlt; ${notes.last()}")
        if ("scoreboard:show-scoreboard" in names) odd("scoreboard:show-scoreboard noch in settings_settings (alte Zeile, im Code entfernt); ${notes.last()}")
    }
    scenario("infra-13", "Schema-Override per Umgebungsvariable validiert") { requireDestructive(); skip("Braucht Microservice-Neustart mit geänderter Umgebung") }
    scenario("infra-14", "Friends-Cooldown-Env ungültig") { requireDestructive(); skip("Braucht Microservice-Neustart mit geänderter Umgebung") }
    scenario("infra-15", "RabbitMQ-Verbindungen surf-core") {
        val conns = net.rabbit("connections")
        val names = Regex("\"connection_name\":\"([^\"]*)\"").findAll(conns).map { it.groupValues[1] }.toList()
        val consumers = names.count { it == "surf-core/consumer" }
        val publishers = names.count { it == "surf-core/publisher" }
        val queues = Regex("\"name\":\"(surf-core[^\"]*)\"").findAll(net.rabbit("queues")).map { it.groupValues[1] }.toList()
        // One connection pair per process: Paper, Minestom, Velocity, velocity-bots, microservice.
        check(consumers == 5 && publishers == 5) { "surf-core/consumer: $consumers, /publisher: $publishers (erwartet je genau 5: Paper, Minestom, Velocity, velocity-bots, Microservice)" }
        check("surf-core" in queues) { "Queue surf-core fehlt: $queues" }
        note("$consumers× surf-core/consumer, $publishers× surf-core/publisher; Queues: ${queues.map { it.replace(Regex("[0-9a-f-]{36}"), "<uuid>") }.distinct()}")
    }
    scenario("infra-16", "Keine Alt-Queues/-Verbindungen") {
        val all = net.rabbit("queues") + net.rabbit("connections")
        val old = listOf("surf-chat", "surf-clan", "surf-friends", "surf-settings", "surf-playtime", "surf-shrieker", "surf-player").filter { all.contains("\"$it") }
        check(old.isEmpty()) { "Alte Namen gefunden: $old" }
        note("Keine Queues/Verbindungen alter Einzel-Plugins")
    }
    scenario("infra-17", "Redis-Schlüssel") {
        on(PAPER, admin, p1)
        vanish(admin, true); admin.cmd("msg ${P1} hi"); sleep(1000)
        val keys = net.redis("--scan", "--count", "1000").lines().filter { it.isNotBlank() }
        vanish(admin, false)
        val core = keys.filter { it.contains("surf-core:") || it.contains("surf-core_") }
        note("${keys.size} Schlüssel, surf-core: ${core.map { it.replace(Regex("[0-9a-f-]{36}"), "<uuid>") }.distinct().take(15)}")
        if (keys.any { it.startsWith("surf-vanish:") || it.startsWith("surf-chat:") || it.startsWith("surf-clan:") || it.contains("surf-player") }) bad("Alte Schlüsselnamen vorhanden; ${notes.last()}")
        // surf-redis keeps sync structures under its own prefix, with ':' of the id replaced by '_'
        // (docs/protocol.md): the sync map surf-core:vanish:vanished-players is stored here.
        val vanishKeys = keys.filter { it.startsWith("surf-redis:sync:map:surf-core_vanish_vanished-players:") }
        if (vanishKeys.isEmpty()) bad("Kein Schlüssel surf-redis:sync:map:surf-core_vanish_vanished-players:*; ${notes.last()}")
        note("Vanish-Sync-Map: ${vanishKeys.sorted()}")
        // The online players of the network: surf-core:player:players.
        val playerKeys = keys.filter { it.startsWith("surf-redis:sync:map:surf-core_player_players:") }
        if (playerKeys.isEmpty()) bad("Kein Schlüssel surf-redis:sync:map:surf-core_player_players:*")
    }
    scenario("infra-18", "Paper: effektive Konfiguration pro Feature aus dem Config-Store") {
        // Since surf-core 3.0 the configs live in the config store; every registered config is
        // written to cache/effective/<feature>[.<section>].json (and cache/config.json holds the entries).
        val ls = net.ls("paper", "${dataDir(PAPER)}/cache")
        val files = listOf("chat.config", "chat.ai-moderation", "vanish", "clan", "playtime", "nametag", "tab", "minimap.config", "minimap.xaero", "minimap.journeymap", "minimap.voxelmap", "queue.server", "contentcreator")
            .map { "$it.json" } + "config.json"
        val missing = files.filter { !ls.contains(it) }
        check(missing.isEmpty()) { "Fehlend: $missing" }
        note("Alle ${files.size} Dateien vorhanden")
    }
    scenario("infra-19", "Minestom-Datenordner pro Feature") {
        val ls = net.ls("minestom", dataDir(LOBBY))
        val dirs = Regex("""/([a-z]+):""").findAll(ls).map { it.groupValues[1] }.toList()
        check("vanish" !in dirs && "shrieker" !in dirs) { "vanish/shrieker-Ordner auf Minestom: $dirs" }
        note("Ordner: $dirs")
    }
    scenario("infra-20", "Velocity-Datenordner") {
        val ls = net.ls("velocity", dataDir("velocity"))
        val dirs = Regex("""/([a-z]+):""").findAll(ls).map { it.groupValues[1] }.toList()
        note("Ordner: $dirs; connection/config.yml ${ls.contains("config.yml")}, queue/velocity.yml ${ls.contains("velocity.yml")}")
    }
    scenario("infra-21", "Keine alten Plugin-Ordner/JARs") {
        val old = listOf("surf-chat", "surf-clan", "surf-friends", "surf-vanish", "surf-tab", "surf-nametag", "surf-settings", "surf-queue", "surf-playtime")
        val found = mutableListOf<String>()
        for ((svc, dir) in listOf("paper" to "/data/plugins", "velocity" to "/server/plugins", "minestom" to "/server/plugins")) {
            val ls = net.compose("exec", "-T", svc, "ls", dir).out.lines().map { it.trim() }
            found += ls.filter { f -> old.any { f.startsWith(it) } }.map { "$svc:$it" }
        }
        check(found.isEmpty()) { "Alte Plugins: $found" }
        note("Keine alten Einzel-Plugins in paper/velocity/minestom")
    }
    scenario("infra-22", "Microservice-Config social.properties") {
        val props = net.cat("microservice", "/app/config/social.properties")
        val log = net.logs("microservice")
        note("social.properties: „${props.lines().firstOrNull { it.contains("token") }?.trim()}“; Log „Discord bot token is not configured!“: ${log.contains("Discord bot token is not configured")}")
    }
    scenario("infra-23", "Microservice-Neustart: Clients verbinden neu") {
        requireDestructive()
        on(PAPER, admin)
        net.restart("microservice"); sleep(20000)
        on(PAPER, admin)
        note(answerContains(admin, "friend list", "Freund"))
        note(answerContains(admin, "settings info chat:pings", "Die Einstellung"))
        note(answer(admin, "clan list"))
        note(answerContains(admin, "playtime", "Spielzeit"))
    }
    scenario("infra-24", "Redis-Neustart: Reconnect") {
        requireDestructive()
        net.restart("redis"); sleep(15000)
        on(PAPER, admin); on(LOBBY, p1)
        val t = uniq(); val m = p1.mark(); admin.cmd("msg ${P1} $t")
        p1.expect(t, since = m, timeout = 10000)
        note("Nach Redis-Neustart: PN Paper→Lobby zugestellt")
    }
    scenario("infra-25", "RabbitMQ-Neustart: Reconnect") {
        requireDestructive()
        net.restart("rabbitmq"); sleep(30000)
        val out = net.console(PAPER, "clan list", 4000)
        note("Paper-Konsole „clan list“ nach RabbitMQ-Neustart: „${out.lines().filter { it.isNotBlank() }.takeLast(3).joinToString(" ⏎ ").take(200)}“")
    }
    scenario("infra-26", "Microservice offline: Fehlerverhalten") {
        requireDestructive()
        on(PAPER, admin)
        net.compose("stop", "microservice")
        try {
            val a = runCatching { answer(admin, "friend list", 8000) }.getOrElse { "keine Antwort" }
            note("Bei gestopptem Microservice: /friend list → „${a.take(150)}“")
        } finally {
            net.compose("start", "microservice"); sleep(20000)
        }
        note(answerContains(admin, "friend list", "Freund"))
    }
    scenario("infra-27", "Paper-Shutdown sauber") {
        requireDestructive()
        restartPaper()
        val log = net.logs("paper", 3000)
        check(!log.contains("Failed to disable feature")) { "„Failed to disable feature“ im Log" }
        note("Kein „Failed to disable feature“ beim Neustart")
    }
    scenario("infra-28", "Minestom-Shutdown sauber") {
        requireDestructive()
        restartServices("minestom")
        check(!net.logs("minestom", 3000).contains("Failed to disable feature")) { "„Failed to disable feature“ im Log" }
        note("Kein „Failed to disable feature“")
    }
    scenario("infra-29", "Serverwechsel Paper → Minestom → Paper") {
        on(PAPER, p1); on(LOBBY, p1); on(PAPER, p1)
        val f = footer(p1)
        check(f.contains("paper")) { "Footer „$f“" }
        check(p1.teams.isNotEmpty()) { "Keine Nametag-Teams" }
        note("Nach Paper→Lobby→Paper: Footer „${f.lines().firstOrNull { it.contains("befindest") }?.trim()}“, ${p1.teams.size} Teams, keine Fehler")
    }
    scenario("infra-30", "Persistenz nach Komplett-Neustart") { requireDestructive(); skip("Kompletter Netzwerk-Neustart nicht im Lauf") }
    scenario("infra-31", "Friend-Cooldowns: Aufräumen beim Start") {
        requireDestructive()
        net.sql("""INSERT INTO "surf-friends".friend_request_cooldowns (sender_uuid, receiver_uuid, decline_count, withdraw_count, expires_at) VALUES ('${offlineUuid("${P2}")}', '${offlineUuid("${A}")}', 1, 0, (now() at time zone 'utc') - interval '40 days')""")
        net.restart("microservice"); sleep(20000)
        val rows = net.sql("""SELECT count(*) FROM "surf-friends".friend_request_cooldowns WHERE sender_uuid = '${offlineUuid("${P2}")}'""")
        check(rows[0][0] == "0") { "Abgelaufener Cooldown nicht gelöscht" }
        note("Abgelaufener Cooldown beim Start gelöscht")
    }
    scenario("infra-32", "Velocity: Settings-Cache beim Login") {
        val since = java.time.Instant.now()
        quit(p1); join(p1); sleep(2000)
        val log = net.logsSince("velocity-bots", since)
        check(!log.contains("Failed to cache settings")) { "Warnung im Log" }
        note("Keine „Failed to cache settings“-Warnung beim Login von ${P1}")
    }
    scenario("infra-33", "Placeholder-Expansion geladen") {
        val p = net.logsOfCurrentRun("paper"); val v = net.logsOfCurrentRun("velocity")
        note("Paper erwähnt Expansion clan: ${p.contains("clan", true) && p.contains("expansion", true)}; Velocity: ${v.contains("clan", true) && v.contains("expansion", true)}")
    }
    scenario("infra-34", "LuckPerms-Änderung propagiert") {
        on(PAPER, admin, p1)
        lp("user ${p1.uuid} meta setprefix 100 <red>[Test]")
        try {
            // Paper's tab shows the display name without the LuckPerms prefix, as surf-tab did
            // (product decision); the nametag and the Minestom tab carry the prefix.
            val tab = tabDisplay(admin, p1)
            val tag =eventually(8000, "Nametag-Prefix") { admin.teamOf("${P1}")?.prefix?.let { dev.slne.surf.core.tests.bot.Text.plain(it) }?.takeIf { it.contains("[Test]") } }
            on(LOBBY, admin, p1); sleep(1500)
            val lobby = tabDisplay(admin, p1)
            note("Paper Tab „$tab“, Nametag „$tag“; Lobby Tab „$lobby“")
            if (!lobby.contains("[Test]")) bad("Minestom-Tab ohne Prefix: „$lobby“; ${notes.joinToString()}")
        } finally {
            lp("user ${p1.uuid} meta removeprefix 100"); sleep(1000)
        }
    }
    scenario("infra-35", "Redis: nur Schlüssel unter surf-core:*") {
        val keys = net.redis("--scan", "--count", "1000").lines().filter { it.isNotBlank() }
        val old = keys.filter { k ->
            listOf("surf-chat:", "surf-vanish:", "surf-clan:", "surf-friends:", "surf-queue:", "surf-settings:").any { k.startsWith(it) } ||
                k.endsWith("_v2") || k.contains(":v3:") || k.contains("surf-player") ||
                // surf-core 2.x names without a feature segment
                listOf("surf-core:surf-players", "surf-core_surf-players", "surf-core:surf-servers", "surf-core_surf-servers", "surf-core:authentification", "surf-core_authentification").any { k.contains(it) }
        }
        check(old.isEmpty()) { "Alte Schlüssel: ${old.take(5)}" }
        note("${keys.size} Schlüssel, keine alten Präfixe; surf-core-Gruppen: ${keys.filter { it.contains("surf-core:") }.map { it.substringAfter("surf-core:").substringBefore(':') }.distinct()}")
    }
    scenario("infra-36", "RabbitMQ: nur Queue surf-core") {
        val queues = Regex("\"name\":\"([^\"]*)\"").findAll(net.rabbit("queues")).map { it.groupValues[1] }.filter { it.startsWith("surf-core") || it.startsWith("surf-player") }.toList()
        val other = queues.filter { it != "surf-core" && !it.startsWith("surf-core.callback.") }
        check("surf-core" in queues && other.isEmpty()) { "Queues: $queues" }
        note("surf-core + ${queues.count { it.startsWith("surf-core.callback.") }} Callback-Queues")
    }
    scenario("infra-37", "LuckPerms: default hat Spielerbefehle") {
        val d = net.velocity("lpv group default permission info")
        val a = net.velocity("lpv group admin permission info")
        check(d.contains("surf.core.command.*")) { "default: ${d.take(200)}" }
        check(a.contains("*")) { "admin: ${a.take(200)}" }
        note("default: surf.core.command.*; admin: *")
    }
    scenario("infra-38", "LuckPerms: DevPlayer1 ohne Team-, Admin- und Perk-Rechte") {
        val checks = listOf("surf.core.command.clan.revoke" to "true", "surf.core.command.friend.add" to "true",
            "surf.core.admin" to "undefined", "surf.core.team.spy" to "undefined", "surf.core.team.vanish" to "undefined",
            "surf.core.clan.color.foreground" to "undefined", "surf.core.playtime.others" to "undefined", "surf.core.vanish.bypass" to "undefined")
        val wrong = checks.mapNotNull { (node, want) ->
            val out = net.velocity("lpv user ${offlineUuid(P1)} permission check $node")
            if (out.contains(want, true)) null else "$node: ${out.lines().firstOrNull { it.contains(node) || it.contains("result", true) }?.trim() ?: out.take(80)}"
        }
        check(wrong.isEmpty()) { wrong.joinToString("; ") }
        note("Spielerbefehle true, Team/Admin/Perks undefined")
    }
    scenario("infra-39", "/surfcore-Übersicht") {
        on(PAPER, admin)
        val m = admin.run("surfcore")
        val r = admin.expect("Administration", since = m)
        sleep(800)
        val all = admin.messagesSince(m)
        val hover = all.flatMap { it.hovers }.firstOrNull { it.second.contains("Klicke, um die Aktionen anzuzeigen") }
        val click = all.flatMap { it.clicks }.firstOrNull { it.value.startsWith("/surfcore ") }
        check(hover != null && click != null) { "Hover/Klick fehlt: „${r.plain.take(200)}“" }
        note("„${r.plain.trim().replace("\n", " ⏎ ").take(250)}“; Klick ${click!!.value}")
    }
    scenario("infra-40", "/surfcorevelocity-Übersicht") {
        on(LOBBY, admin)
        note(helpContains(admin, "surfcorevelocity", "Administration", "settings", "clan", "connection", "queue"))
    }
    scenario("infra-41", "Alte Admin-Wurzeln entfernt") {
        on(PAPER, admin)
        val roots = listOf("surfchat", "sc", "squeue", "playtimeadmin", "surftab", "surfsettings", "minimapcompanion", "surfcontentcreator", "squeue-velocity", "surfsocial")
        val present = roots.filter { it in admin.commandRoots.map { r -> r.lowercase() } }
        check(present.isEmpty()) { "Noch vorhanden: $present" }
        note("Keine der alten Wurzeln im Befehlsbaum")
    }
    scenario("infra-42", "Alte Befehle und Varianten entfernt") {
        on(PAPER, admin)
        // /clanchat stays: it is a documented shortcut of /clan chat (docs/command-conventions.md, clan-108).
        val gone = listOf("nick", "f").filter { it in admin.commandRoots }
        check(gone.isEmpty()) { "Noch vorhanden: $gone" }
        val accepted = mutableListOf<String>()
        for (cmd in listOf("clan admin reload", "clan player settings invite", "clan options tagcolor foreground FF0000", "clan setdiscord NULL", "clan disband", "friend decline ${P1}", "spy #clear", "slowchat #status", "slowchat on", "ignore #list", "settings chat:pings #info", "vanish reload")) {
            val m = admin.run(cmd)
            // Look for the rejection instead of taking the first message: surf-core sends unrelated
            // info messages (e.g. the "Du befindest dich momentan" notice) at any time.
            sleep(700) // twelve commands in a row otherwise trip Paper's spam kick
            val rejected = admin.await(6000, m) { it.plain.contains("command.unknown") || it.plain.contains("Incorrect argument") || it.plain.contains("Unknown") }
            if (rejected == null) accepted += "/$cmd → „${admin.since(m).firstOrNull()?.plain?.trim()?.take(80)}“"
        }
        check(accepted.isEmpty()) { "Nicht abgelehnt: $accepted" }
        note("nick, f unbekannt; 12 alte Varianten abgelehnt")
    }
    scenario("infra-43", "Hilfe-Zeilen klickbar") {
        on(PAPER, p1)
        val m = p1.run("friend")
        sleep(1200)
        val all = p1.messagesSince(m)
        val hover = all.flatMap { it.hovers }.firstOrNull { it.second.contains("Klicke, um den Befehl einzufügen") }
        val click = all.flatMap { it.clicks }.firstOrNull { it.value == "/friend add " }
        check(hover != null && click?.action?.contains("suggest", true) == true) { "Hover/Klick: ${all.flatMap { it.clicks }.map { it.action + ":" + it.value }.take(5)}" }
        note("Hover „${hover!!.second}“, Klick fügt „/friend add “ ein")
    }
    scenario("infra-44", "Einstellungen netzwerkweit synchron") {
        on(PAPER, p1); on(LOBBY, admin)
        setSetting(p1, "chat:pings", false)
        try {
            on(LOBBY, p1)
            val m = p1.run("settings info chat:pings")
            val r = p1.expect("hat den Wert", since = m)
            check(r.plain.contains("false")) { "Lobby: „${r.plain.trim()}“" }
            val m2 = p1.mark(); admin.chat("${P1} ${uniq()}"); sleep(1500)
            val ping = p1.since(m2).any { it.kind == dev.slne.surf.core.tests.bot.Received.Kind.SOUND && it.extra.contains("chicken") }
            check(!ping) { "Ping-Sound trotz chat:pings aus in der Lobby" }
            note("Lobby sofort: „${r.plain.trim()}“, kein Ping")
        } finally { setSetting(p1, "chat:pings", true) }
    }
}
