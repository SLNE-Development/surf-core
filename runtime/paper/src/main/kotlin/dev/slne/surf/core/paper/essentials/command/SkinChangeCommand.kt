package dev.slne.surf.core.paper.essentials.command

import com.destroystokyo.paper.profile.ProfileProperty
import com.github.shynixn.mccoroutine.folia.entityDispatcher
import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.arguments.StringArgument
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.VisibleLocalPlayerArgument
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.essentials.util.skin.SkinData
import dev.slne.surf.core.paper.essentials.util.skin.retrieveSkin
import dev.slne.surf.core.paper.plugin
import kotlinx.coroutines.withContext
import org.bukkit.entity.Player

/**
 * `/surfcore essentials skin set <player> [target]` gives the target (yourself by default) the skin
 * of any Mojang account, `… skin reset [target]` restores the own skin.
 */
fun skinAction() = PaperAdminAction(
    "skin",
    CorePermissions.Essentials.SKIN_CHANGE_COMMAND,
    "essentials.admin.help.skin",
    "set <player> [target] | reset [target]",
    // top level only, as in the former surf-essentials: `/skin <player> [target]` (same as `set`)
    shortcutForms = listOf({ configureSkinSet() }),
) {
    subcommand("reset") {
        withOptionalArguments(targetArgument())

        anyExecutorSuspend { sender, args ->
            val target = args.getOptional("target").orElse(null) as Player?

            if (target == null) {
                val player = sender.sourcePlayer()
                player.sendTranslated("essentials.skin.reset-self-loading")

                val skinData = retrieveSkin(player.name)
                    ?: sender.failTranslated("essentials.skin.reset-self-failed")
                assignSkin(player, skinData)

                player.sendTranslated("essentials.skin.reset-self")
                return@anyExecutorSuspend
            }

            sender.sendTranslated("essentials.skin.reset-other-loading", "player" to target.name)

            val skinData = retrieveSkin(target.name) ?: run {
                sender.sendTranslated("essentials.skin.reset-other-failed", "player" to target.name)
                return@anyExecutorSuspend
            }
            assignSkin(target, skinData)

            sender.sendTranslated("essentials.skin.reset-executor", "player" to target.name)
            target.sendTranslated("essentials.skin.reset-target")
        }
    }

    // `set` instead of arguments on the action itself: CommandAPI appends the `reset` literal after
    // the parent's arguments, which breaks `/surfcore` when the parent has optional ones.
    subcommand("set") { configureSkinSet() }
}

private fun CommandAPICommand.configureSkinSet() {
    withArguments(StringArgument("player"))
    withOptionalArguments(targetArgument())

    anyExecutorSuspend { sender, args ->
        val player: String by args
        val target = args.getOptional("target").orElse(null) as Player?

        if (target == null) {
            val self = sender.sourcePlayer()
            self.sendTranslated("essentials.skin.set-self-loading")

            val skinData = retrieveSkin(player) ?: sender.failTranslated("essentials.skin.set-self-not-found")
            assignSkin(self, skinData)

            self.sendTranslated("essentials.skin.set-self", "skin" to player)
            return@anyExecutorSuspend
        }

        sender.sendTranslated("essentials.skin.set-other-loading", "skin" to player)

        val skinData = retrieveSkin(player) ?: run {
            sender.sendTranslated("essentials.skin.set-other-not-found", "skin" to player)
            return@anyExecutorSuspend
        }
        assignSkin(target, skinData)

        sender.sendTranslated("essentials.skin.set-executor", "player" to target.name)
        target.sendTranslated("essentials.skin.set-target", "skin" to player)
    }
}

/** The player whose skin changes: online on this server and visible to the sender. */
private fun targetArgument() = VisibleLocalPlayerArgument("target").apply {
    withPermission(CorePermissions.Essentials.SKIN_CHANGE_COMMAND_OTHERS)
}

private suspend fun assignSkin(player: Player, skin: SkinData) =
    withContext(plugin.entityDispatcher(player)) {
        val profile = player.playerProfile.apply {
            setProperty(ProfileProperty("textures", skin.value, skin.signature))
        }
        player.playerProfile = profile
    }
