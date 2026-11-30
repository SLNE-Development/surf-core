package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentOnePlayer
import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import dev.slne.surf.core.paper.essentials.util.util.appendCommandButton
import dev.slne.surf.core.paper.essentials.util.util.appendLinkButton
import dev.slne.surf.core.paper.essentials.util.util.appendPrefixedKeyArrowLine
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player

fun infoCommand() = commandTree("pinfo") {
    withPermission(EssentialsPermissionRegistry.INFO_COMMAND)
    entitySelectorArgumentOnePlayer("player") {
        anyExecutor { executor, args ->
            val player: Player by args

            val name = player.name
            val uuid = player.uniqueId.toString()
            val ip = "${player.address?.address?.hostAddress}:${player.address?.port}"
            val host =
                "${player.virtualHost?.hostName ?: "Unbekannt"}: ${player.virtualHost?.port ?: "Unbekannt"}"
            val client = player.clientBrandName
            val labyProfile = "https://laby.net/${player.name}"
            val nameMcProfile = "https://de.namemc.com/profile/${player.name}"
            val health =
                "${player.health}/${player.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0}"
            val food = "${player.foodLevel}/20"
            val location =
                "Welt: ${player.world.name}, X: ${player.location.blockX}, Y: ${player.location.blockY}, Z: ${player.location.blockZ}"

            val ping = "${player.ping}ms"

            executor.sendText {
                appendNewline()
                appendInfoPrefix()
                info("Spielerinformationen für ")
                variableValue(player.name.toSmallCaps())

                appendPrefixedKeyArrowLine("Name", name)
                appendPrefixedKeyArrowLine("UUID", uuid)
                appendPrefixedKeyArrowLine("IP", ip)
                appendPrefixedKeyArrowLine("Host", host)
                appendPrefixedKeyArrowLine("Client", client ?: "Unbekannt")
                appendPrefixedKeyArrowLine("Leben", health)
                appendPrefixedKeyArrowLine("Hunger", food)
                appendPrefixedKeyArrowLine("Ping", ping)
                appendPrefixedKeyArrowLine("Standort", location)

                appendNewSuccessPrefixedLine {
                    appendLinkButton("Laby.net Profil", labyProfile)
                    appendSpace()
                    appendLinkButton("NameMC Profil", nameMcProfile)
                    appendSpace()
                    appendCommandButton("Teleportieren", "/tp $name")
                }
            }
        }
    }
}

