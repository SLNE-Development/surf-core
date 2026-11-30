package dev.slne.surf.core.tests.scenarios

import dev.slne.surf.core.tests.dsl.Ctx
import dev.slne.surf.core.tests.dsl.Prefix
import dev.slne.surf.core.tests.dsl.scenario
import kotlin.math.abs

/**
 * The essentials overrides of vanilla commands, checked against vanilla 26.3 behaviour
 * (docs/essentials-vanilla-parity.md): what the client sees (position, rotation, inventory,
 * experience bar, effects) besides the essentials messages.
 */
fun registerEssentials() {
    scenario("essentials-01", "/tp: Koordinaten, Rotation bleibt, relative Angaben") {
        on(PAPER, admin)
        // vanilla has no `tp <location> <rotation>` without targets
        val m = admin.run("tp @s 100 120 100 90 10")
        admin.expect("Du wurdest zu", "teleportiert", since = m, prefix = Prefix.Success)
        eventually(5000, "Position 100 120 100") { if (near(admin.x, 100.5, 100.0) && near(admin.y, 120.0) && near(admin.z, 100.5, 100.0)) true else null }
        check(near(admin.yaw.toDouble(), 90.0) && near(admin.pitch.toDouble(), 10.0)) { "Rotation nach tp … 90 10: ${admin.yaw}/${admin.pitch}" }

        // without a rotation the target keeps its own (the old command reset it to 0/0)
        admin.run("tp 110 120 110"); sleep(1500)
        check(near(admin.yaw.toDouble(), 90.0) && near(admin.pitch.toDouble(), 10.0)) { "Rotation nicht behalten: ${admin.yaw}/${admin.pitch}" }
        admin.run("tp ~ ~5 ~"); sleep(1500)
        check(near(admin.y, 125.0)) { "tp ~ ~5 ~: y=${admin.y}" }
        note("tp setzt Position und Rotation, ohne Rotation bleibt sie (yaw ${admin.yaw}), relative Koordinaten gehen")
    }

    scenario("essentials-02", "/tp <targets> <destination> und von der Konsole") {
        on(PAPER, admin, p1)
        admin.run("tp 0 120 0"); sleep(1500)
        val m = admin.run("tp $P1 $A")
        admin.expect(P1, "wurde zu", A, "teleportiert", since = m, prefix = Prefix.Success)
        eventually(5000, "$P1 bei $A") { if (near(p1.x, admin.x) && near(p1.z, admin.z)) true else null }

        net.console(PAPER, "tp $P1 50 130 50 0 0", waitMs = 2000)
        eventually(5000, "Konsolen-tp von $P1") { if (near(p1.y, 130.0) && near(p1.x, 50.5, 50.0)) true else null }
        note("tp <targets> <destination> und Konsolen-tp funktionieren")
    }

    scenario("essentials-03", "/give: Anzahl, Stapel, Grenzen") {
        on(PAPER, admin)
        admin.cmd("clear"); sleep(1500)
        val m = admin.run("give @s minecraft:diamond 130")
        admin.expect("130x", since = m, prefix = Prefix.Success)
        val total = eventually(5000, "130 Diamanten im Inventar") {
            admin.inventory.values.filter { it.id != 0 }.sumOf { it.amount }.takeIf { it == 130 }
        }
        val e = admin.run("give @s minecraft:diamond 6401")
        admin.expect("Es können höchstens", since = e, prefix = Prefix.Error)
        admin.cmd("clear")
        note("give 130 → $total Items in 3 Stapeln, 6401 abgelehnt")
    }

    scenario("essentials-04", "/xp set setzt sichtbare Level (B5)") {
        on(PAPER, admin)
        admin.cmd("xp set @s 0 points"); admin.cmd("xp set @s 0 levels"); sleep(1000)
        val m = admin.run("xp set @s 7 levels")
        admin.expect("gesetzt", since = m, prefix = Prefix.Success)
        eventually(5000, "Level 7 auf der Erfahrungsleiste") { if (admin.xpLevel == 7) true else null }
        val q = admin.run("xp query @s levels")
        admin.expect("7", since = q)
        admin.cmd("xp set @s 0 levels")
        note("xp set @s 7 levels → Leiste zeigt Level ${7}, query bestätigt")
    }

    scenario("essentials-05", "/effect: Stufe 0, Partikel sichtbar, Dauer, infinite (B6)") {
        on(PAPER, admin)
        admin.cmd("effect clear @s"); sleep(1000)
        val m = admin.run("effect give @s minecraft:haste")
        admin.expect("vergeben", since = m, prefix = Prefix.Success)
        val haste = eventually(5000, "Haste-Effekt") { admin.effects["haste"] ?: admin.effects["dig_speed"] }
        check(haste.amplifier == 0) { "Standard-Stufe ${haste.amplifier}, erwartet 0" }
        check(haste.particles) { "Partikel standardmäßig versteckt" }
        check(haste.duration in 500..600) { "Standarddauer ${haste.duration} Ticks, erwartet 600 (30 s)" }

        admin.cmd("effect give @s minecraft:speed infinite 2 true"); sleep(1500)
        val speed = eventually(5000, "Speed-Effekt") { admin.effects["speed"] }
        check(speed.amplifier == 2 && !speed.particles && speed.duration == -1) { "speed infinite 2 true → $speed" }
        admin.cmd("effect clear @s")
        note("effect give: Stufe 0, Partikel an, 600 Ticks; infinite/Stufe 2/hideParticles wie Vanilla")
    }

    scenario("essentials-06", "/gamerule: Schlüssel ohne Namespace, Abfrage (B10)") {
        on(PAPER, admin)
        sleep(2000) // Paper kicks for command spam right after the previous scenario
        val m = admin.run("gamerule keep_inventory true")
        admin.expect("Die Spielregel", "true", since = m, prefix = Prefix.Success)
        sleep(1500)
        val q = admin.run("gamerule keep_inventory")
        admin.expect("ist aktuell auf", "true", since = q)
        sleep(1500)
        val q2 = admin.run("gamerule minecraft:keep_inventory")
        admin.expect("ist aktuell auf", since = q2)
        sleep(1500)
        admin.cmd("gamerule keep_inventory false")
        val console = net.console(PAPER, "gamerule keep_inventory")
        note("gamerule keep_inventory setzen/abfragen mit und ohne minecraft:, Konsole: „${console.lines().lastOrNull { it.isNotBlank() }?.take(120)}“")
    }

    scenario("essentials-07", "/time: set day, add negativ, query") {
        on(PAPER, admin)
        val m = admin.run("time set day")
        admin.expect("Die Zeit wurde auf", since = m, timeout = 15000)
        note(answerContains(admin, "time query time", "Uhr"))
        val a = admin.run("time add -100")
        admin.expect("zurückgedreht", since = a, timeout = 15000)
        note(answerContains(admin, "time query gametime"))
    }

    scenario("essentials-08", "/list mit Namen und uuids (B8)") {
        on(PAPER, admin, p1)
        note(answerContains(admin, "list", A, P1))
        note(answerContains(admin, "list uuids", admin.uuid.toString()))
    }

    scenario("essentials-09", "/function führt Funktionen aus (B1), auch mit Makros") {
        on(PAPER, admin)
        val root = "/data/world/datapacks/b8test"
        net.compose("exec", "-T", "paper", "mkdir", "-p", "$root/data/b8/function")
        net.write("paper", "$root/pack.mcmeta", """{"pack":{"description":"b8 test","min_format":[100,0],"max_format":[200,0]}}""")
        net.write("paper", "$root/data/b8/function/hello.mcfunction", "tellraw @s \"b8-function-ok\"\n")
        net.write("paper", "$root/data/b8/function/macro.mcfunction", "\$tellraw @s \"b8-macro-\$(v)\"\n")
        net.console(PAPER, "reload", waitMs = 6000)
        val m = admin.run("function b8:hello")
        admin.expect("b8-function-ok", since = m, timeout = 8000)
        admin.expect("Die Funktion", "ausgeführt", since = m, prefix = Prefix.Success)
        val mm = admin.run("function b8:macro {v:42}")
        admin.expect("b8-macro-42", since = mm, timeout = 8000)
        note("function b8:hello und Makro {v:42} laufen (vorher ClassCastException)")
    }
}

private fun near(actual: Double, vararg expected: Double) = expected.any { abs(actual - it) < 0.6 }
