package dev.slne.surf.core.paper.essentials.command

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentOnePlayer
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.common.permission.CorePermissions
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player

fun infoCommand() = commandTree("pinfo") {
    withPermission(CorePermissions.Essentials.INFO_COMMAND)
    visibleEntitySelectorArgumentOnePlayer("player") {
        anyExecutor { executor, args ->
            val player: Player by args
            val language = executor.language()
            val unknown = SurfTranslations.translator.raw("essentials.pinfo.unknown", language)

            val name = player.name
            val labyProfile = "https://laby.net/${player.name}"
            val nameMcProfile = "https://de.namemc.com/profile/${player.name}"

            executor.sendMessage(
                SurfTranslations.translate(
                    language,
                    "essentials.pinfo.details",
                    "title" to player.name.toSmallCaps(),
                    "name" to name,
                    "uuid" to player.uniqueId.toString(),
                    "ip" to "${player.address?.address?.hostAddress}:${player.address?.port}",
                    "host" to "${player.virtualHost?.hostName ?: unknown}: ${player.virtualHost?.port ?: unknown}",
                    "client" to (player.clientBrandName ?: unknown),
                    "health" to "${player.health}/${player.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0}",
                    "food" to "${player.foodLevel}/20",
                    "ping" to "${player.ping}ms",
                    "world" to player.world.name,
                    "x" to player.location.blockX.toString(),
                    "y" to player.location.blockY.toString(),
                    "z" to player.location.blockZ.toString(),
                    "laby" to linkButton(language, "essentials.pinfo.laby-button", labyProfile),
                    "namemc" to linkButton(language, "essentials.pinfo.namemc-button", nameMcProfile),
                    "teleport" to SurfTranslations.translate(language, "essentials.pinfo.teleport-button")
                        .clickEvent(ClickEvent.runCommand("/tp $name")),
                )
            )
        }
    }
}

private fun linkButton(language: String, key: String, link: String): Component =
    SurfTranslations.translate(language, key)
        .clickEvent(ClickEvent.openUrl(link))
        .hoverEvent(SurfTranslations.translate(language, "essentials.pinfo.link-hover", "link" to link))
