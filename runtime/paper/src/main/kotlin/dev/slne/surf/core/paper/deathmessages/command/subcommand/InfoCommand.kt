package dev.slne.surf.core.paper.deathmessages.command.subcommand

import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.deathmessages.command.deathIdArgument
import dev.slne.surf.core.paper.deathmessages.command.findDeath
import dev.slne.surf.core.paper.deathmessages.command.sendDeathInfoMessage

/** `/death info <deathId>`: the details of one death. */
fun infoCommand() = subcommand("info") {
    withPermission(CorePermissions.DeathMessages.TEAM_DEATH_INFO)
    deathIdArgument()

    anyExecutorSuspend { sender, args ->
        sender.sendDeathInfoMessage(args.findDeath(sender))
    }
}
