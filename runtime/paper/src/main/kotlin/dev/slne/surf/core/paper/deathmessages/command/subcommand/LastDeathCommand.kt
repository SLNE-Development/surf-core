package dev.slne.surf.core.paper.deathmessages.command.subcommand

import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.core.command.args.awaiting
import dev.slne.surf.core.api.paper.command.argument.offlinePlayerArgument
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.deathmessages.command.sendDeathInfoMessage
import dev.slne.surf.core.paper.deathmessages.database.repository.DeathRepository

/** `/death last <player>`: the details of the last death of a player. */
fun lastDeathCommand() = subcommand("last") {
    withPermission(CorePermissions.DeathMessages.TEAM_DEATH_LAST)
    offlinePlayerArgument("player")

    anyExecutorSuspend { sender, args ->
        val surfPlayer = args.awaiting<SurfPlayer?>("player")
            ?: failCommand(sender.translate("common.command.player-not-found"))

        val lastDeath = DeathRepository.findLastDeath(surfPlayer.uuid)
            ?: failCommand(sender.translate("deathmessages.last.no-death"))

        sender.sendDeathInfoMessage(lastDeath, true)
    }
}
