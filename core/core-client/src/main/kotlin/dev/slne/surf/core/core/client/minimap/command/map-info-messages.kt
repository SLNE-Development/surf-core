package dev.slne.surf.core.core.client.minimap.command

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.JoinConfiguration

/**
 * Tells whoever ran `/surfcore minimap info` what the companion knows and sends about the player in [info], in
 * their language.
 */
fun Audience.sendMapInfo(info: MapInfo) = sendMessage(mapInfoMessage(info, language()))

/**
 * What the companion knows and sends about the player in [info], in [language]: one line per key of
 * `minimap.info.*`.
 */
fun mapInfoMessage(info: MapInfo, language: String): Component {
    fun line(key: String, vararg placeholders: Pair<String, Any?>) =
        SurfTranslations.translate(language, key, *placeholders)

    val lastSent = when (info.lastSentLevelId) {
        null -> line("minimap.info.last-sent-none")
        info.levelId -> buildText { success("${info.lastSentLevelId}") }
        else -> buildText { error("${info.lastSentLevelId}") }
    }

    val mods = buildText {
        info.mods.forEachIndexed { index, (mod, installed) ->
            if (index > 0) spacer("  ")
            if (installed) success("${mod.displayName} ✔") else error("${mod.displayName} ✘")
        }
    }

    val global = if (info.globalOverrides.isEmpty()) {
        Component.empty()
    } else {
        line(
            "minimap.info.enforced-global",
            "overrides" to info.globalOverrides.entries.joinToString(", ") { (feature, allowed) -> "${feature.key}=$allowed" }
        )
    }

    val lines = buildList {
        add(line("minimap.info.title", "player" to info.playerName))
        add(line("minimap.info.world", "world" to info.world))
        // Level IDs as plain text: they are identifiers, not amounts to format for the language.
        add(line("minimap.info.level-id", "level-id" to "${info.levelId}", "last-sent" to lastSent))
        add(line("minimap.info.world-name", "name" to info.worldName))
        add(line("minimap.info.mods", "mods" to mods))
        add(line(if (info.disableMaps) "minimap.info.disable-maps-on" else "minimap.info.disable-maps-off"))
        add(
            line(
                "minimap.info.enforced",
                "xaero" to info.xaeroOptions,
                "journeymap" to info.journeyMapOptions,
                "voxelmap" to info.voxelMapOptions,
                "global" to global,
            )
        )

        val tracker = info.tracker
        if (tracker != null) {
            add(
                line(
                    "minimap.info.tracker",
                    "mode" to SurfTranslations.translator.raw(tracker.mode.key, language),
                    "players" to tracker.xaeroPlayers,
                )
            )
        }
    }

    return Component.join(JoinConfiguration.newlines(), lines)
}
