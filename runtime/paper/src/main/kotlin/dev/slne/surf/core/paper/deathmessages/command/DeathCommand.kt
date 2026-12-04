package dev.slne.surf.core.paper.deathmessages.command

import dev.jorel.commandapi.arguments.UUIDArgument
import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.core.core.client.command.CommandHelp
import dev.slne.surf.core.core.client.command.HelpEntry
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.formatDateTime
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.command.helpExecutor
import dev.slne.surf.core.paper.deathmessages.command.subcommand.infoCommand
import dev.slne.surf.core.paper.deathmessages.command.subcommand.inventoryCommand
import dev.slne.surf.core.paper.deathmessages.command.subcommand.lastDeathCommand
import dev.slne.surf.core.paper.deathmessages.command.subcommand.lookupCommand
import dev.slne.surf.core.paper.deathmessages.database.Death
import dev.slne.surf.core.paper.deathmessages.database.repository.DeathRepository
import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.executors.CommandArguments
import java.util.*
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.JoinConfiguration
import net.kyori.adventure.text.event.ClickEvent
import org.bukkit.Location
import org.bukkit.command.CommandSender

/** The node name of the death id argument of `/death info` and `/death inventory`. */
const val DEATH_ID_ARGUMENT = "deathId"

private val deathCommandHelp = CommandHelp(
    "deathmessages.help.title",
    listOf(
        HelpEntry("/death last <player>", "deathmessages.help.last", CorePermissions.DeathMessages.TEAM_DEATH_LAST),
        HelpEntry("/death info <deathId>", "deathmessages.help.info", CorePermissions.DeathMessages.TEAM_DEATH_INFO),
        HelpEntry("/death lookup [--filter value ...]", "deathmessages.help.lookup", CorePermissions.DeathMessages.TEAM_DEATH_LOOKUP),
        HelpEntry("/death inventory <deathId>", "deathmessages.help.inventory", CorePermissions.DeathMessages.TEAM_DEATH_INVENTORY),
    ),
)

/** `/death last|info|lookup|inventory`: the recorded deaths, for staff. */
fun deathCommand() = commandAPICommand("death") {
    withPermission(CorePermissions.DeathMessages.TEAM_DEATH)
    helpExecutor(deathCommandHelp)

    withSubcommand(lastDeathCommand())
    withSubcommand(infoCommand())
    withSubcommand(lookupCommand())
    withSubcommand(inventoryCommand())
}

/** Adds the `<deathId>` argument. */
fun CommandAPICommand.deathIdArgument(): CommandAPICommand = withArguments(UUIDArgument(DEATH_ID_ARGUMENT))

/** The death of the `<deathId>` argument; the command fails if there is none. */
suspend fun CommandArguments.findDeath(sender: CommandSender): Death {
    val deathId: UUID by this
    return DeathRepository.findDeathByUuid(deathId)
        ?: failCommand(sender.translate("deathmessages.argument.death-not-found", "id" to deathId.toString()))
}

/** The text for a missing name or world. */
fun unknownText(language: String): String = SurfTranslations.translator.raw("deathmessages.info.unknown", language)

/** Sends the details of [death] with copyable values and buttons in the sender's language. */
fun CommandSender.sendDeathInfoMessage(death: Death, lastDeath: Boolean = false) {
    val language = language()
    val location = death.location
    val ownServer = ConfigStore.identity.server
    val playerName = server.getOfflinePlayer(death.playerUuid).name ?: unknownText(language)
    val reason = death.reason ?: SurfTranslations.translate(language, "deathmessages.info.reason-unknown")

    fun line(key: String, value: Component) = SurfTranslations.translate(
        language, "deathmessages.info.$key",
        "value" to copyable(value, SurfTranslations.translate(language, "deathmessages.info.$key-hover", "value" to value.plain())),
    )

    fun line(key: String, value: String) = line(key, Component.text(value))

    val separator = SurfTranslations.translate(language, "deathmessages.info.separator")
    val lines = listOf(
        separator,
        line(if (lastDeath) "player-last" else "player", playerName),
        line("time", death.diedAt.formatDateTime(language)),
        line("server", death.server ?: ownServer.takeIf { location != null } ?: unknownText(language)),
        line("world", death.world?.name ?: unknownText(language)),
        line("coordinates", death.blockCoordinates()),
        line("death-id", death.deathUuid.toString()),
        line("reason", reason),
        SurfTranslations.translate(
            language, "deathmessages.info.buttons",
            // a death on another server (or in a world gone since) cannot be teleported to from here
            "teleport" to if (location != null) {
                SurfTranslations.translate(language, "deathmessages.info.teleport-button")
                    .hoverEvent(SurfTranslations.translate(language, "deathmessages.info.teleport-hover"))
                    .clickEvent(ClickEvent.runCommand(location.toTeleportCommand()))
            } else {
                SurfTranslations.translate(language, "deathmessages.info.teleport-unavailable")
                    .hoverEvent(
                        SurfTranslations.translate(
                            language, "deathmessages.info.teleport-unavailable-hover",
                            "server" to (death.server ?: unknownText(language)),
                        )
                    )
            },
            "inventory" to SurfTranslations.translate(language, "deathmessages.info.inventory-button")
                .hoverEvent(SurfTranslations.translate(language, "deathmessages.info.inventory-hover"))
                .clickEvent(ClickEvent.runCommand("/death inventory ${death.deathUuid}")),
        ),
        separator,
    )

    sendMessage(Component.join(JoinConfiguration.newlines(), lines))
}

/** [value] in the variable colour; clicking copies its plain text, hovering shows [hover]. */
private fun copyable(value: Component, hover: Component): Component = buildText {
    append(value.colorIfAbsent(Colors.VARIABLE_VALUE))
    clickCopiesToClipboard(value.plain())
    hoverEvent(hover)
}

private fun Location.toTeleportCommand(): String {
    val tp = "/tp $x $y $z"
    val world = world ?: return tp
    return "$tp ${world.key.asString()}"
}
