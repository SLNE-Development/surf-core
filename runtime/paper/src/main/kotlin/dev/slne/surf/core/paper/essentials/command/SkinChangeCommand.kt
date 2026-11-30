package dev.slne.surf.core.paper.essentials.command

import com.destroystokyo.paper.profile.ProfileProperty
import com.github.shynixn.mccoroutine.folia.entityDispatcher
import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.arguments.StringArgument
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.VisibleLocalPlayerArgument
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.failCommand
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
    "Ändert den Skin oder setzt ihn zurück",
    "set <player> [target] | reset [target]",
) {
    subcommand("reset") {
        withOptionalArguments(targetArgument())

        anyExecutorSuspend { sender, args ->
            val target = args.getOptional("target").orElse(null) as Player?

            if (target == null) {
                val player = sender.sourcePlayer()
                player.sendText {
                    appendInfoPrefix()
                    info("Deine Skin-Daten werden zurückgesetzt...")
                }

                val skinData = retrieveSkin(player.name)
                    ?: failCommand("Deine Skin-Daten konnten nicht zurückgesetzt werden.")
                assignSkin(player, skinData)

                player.sendText {
                    appendSuccessPrefix()
                    success("Deine Skin-Daten wurden erfolgreich zurückgesetzt.")
                }
                return@anyExecutorSuspend
            }

            sender.sendText {
                appendInfoPrefix()
                info("Die Skin-Daten von ")
                variableValue(target.name)
                info(" werden zurückgesetzt...")
            }

            val skinData = retrieveSkin(target.name) ?: run {
                sender.sendText {
                    appendErrorPrefix()
                    error("Die Skin-Daten von ")
                    variableValue(target.name)
                    error(" konnten nicht zurückgesetzt werden.")
                }
                return@anyExecutorSuspend
            }
            assignSkin(target, skinData)

            sender.sendText {
                appendSuccessPrefix()
                success("Die Skin-Daten von ")
                variableValue(target.name)
                success(" wurden zurückgesetzt.")
            }

            target.sendText {
                appendInfoPrefix()
                info("Deine Skin-Daten wurden zurückgesetzt.")
            }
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
            self.sendText {
                appendInfoPrefix()
                info("Die Skin-Daten werden geladen...")
            }

            val skinData = retrieveSkin(player) ?: failCommand("Der Skin konnte nicht gefunden werden.")
            assignSkin(self, skinData)

            self.sendText {
                appendSuccessPrefix()
                success("Dein Skin wurde erfolgreich zu ")
                variableValue(player)
                success(" geändert.")
            }
            return@anyExecutorSuspend
        }

        sender.sendText {
            appendInfoPrefix()
            info("Die Skin-Daten von ")
            variableValue(player)
            info(" werden geladen...")
        }

        val skinData = retrieveSkin(player) ?: run {
            sender.sendText {
                appendErrorPrefix()
                error("Der Skin von ")
                variableValue(player)
                error(" konnte nicht gefunden werden.")
            }
            return@anyExecutorSuspend
        }
        assignSkin(target, skinData)

        sender.sendText {
            appendSuccessPrefix()
            success("Der Skin von ")
            variableValue(target.name)
            success(" wurde geändert.")
        }

        target.sendText {
            appendInfoPrefix()
            info("Dein Skin wurde zu ")
            variableValue(player)
            info(" geändert.")
        }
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
