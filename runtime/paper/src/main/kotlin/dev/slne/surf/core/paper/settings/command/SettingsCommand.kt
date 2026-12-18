package dev.slne.surf.core.paper.settings.command

import dev.jorel.commandapi.arguments.MultiLiteralArgument
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.paper.inventory.framework.open
import dev.slne.surf.core.api.settings.setting.LanguageOverride
import dev.slne.surf.core.api.settings.setting.Setting
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.settings.command.LanguageCommand
import dev.slne.surf.core.core.client.settings.command.SettingsCommandActions
import dev.slne.surf.core.core.client.settings.command.SettingsCommandMessages
import dev.slne.surf.core.core.client.settings.command.settingsCommandHelp
import dev.slne.surf.core.core.client.settings.service.SettingsService
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.helpExecutor
import dev.slne.surf.core.paper.command.toggleArgument
import dev.slne.surf.core.paper.settings.command.argument.settingArgument
import dev.slne.surf.core.paper.settings.menu.openSettingsMenu
import kotlin.system.measureTimeMillis

/**
 * `/settings` opens the menu; `/settings help|toggle|info` work without it.
 */
fun settingsCommand() = commandAPICommand("settings") {
    withPermission(CorePermissions.Settings.COMMAND_SETTINGS)

    // Like Minestom, the profile menu and the platform hook: closes an open inventory first.
    playerExecutor { player, _ -> player.openSettingsMenu() }

    subcommand("help") {
        helpExecutor(settingsCommandHelp)
    }

    subcommand("toggle") {
        withPermission(CorePermissions.Settings.COMMAND_TOGGLE)
        settingArgument("setting")
        toggleArgument("state", optional = true)

        playerExecutor { player, args ->
            val setting: Setting by args
            val state: Boolean? by args

            if (!setting.isBoolean()) {
                player.sendTranslated(SettingsCommandMessages.BOOLEAN_ONLY_KEY)
                return@playerExecutor
            }

            val requestedState = state
            val value = if (requestedState != null) {
                SettingsCommandActions.set(player.uniqueId, player, setting, requestedState)
            } else {
                SettingsCommandActions.toggle(player.uniqueId, player, setting) ?: return@playerExecutor
            }
            player.sendMessage(SettingsCommandMessages.changed(player.language(), setting.name, value))
        }
    }

    subcommand("info") {
        withPermission(CorePermissions.Settings.COMMAND_INFO)
        settingArgument("setting")

        playerExecutor { player, args ->
            val setting: Setting by args
            player.sendMessage(
                SettingsCommandMessages.info(
                    player.language(), setting.name, SettingsCommandActions.get(player.uniqueId, setting)
                )
            )
        }
    }
}

/**
 * `/language <deutsch|english|auto>` sets the language of the sender's texts.
 */
fun languageCommand() = commandAPICommand("language") {
    withPermission(CorePermissions.Settings.COMMAND_LANGUAGE)
    withArguments(MultiLiteralArgument(LanguageCommand.ARGUMENT, *LanguageCommand.LITERALS))

    playerExecutor { player, args ->
        val override = LanguageOverride.byDisplayName(args[LanguageCommand.ARGUMENT] as String) ?: return@playerExecutor
        player.sendMessage(LanguageCommand.set(player.uniqueId, player, override))
    }
}

/**
 * The actions of `/surfcore settings`.
 */
fun settingsAdminActions() = listOf(
    PaperAdminAction("refresh", CorePermissions.Settings.ADMIN_REFRESH, "settings.admin.help.refresh") {
        anyExecutorSuspend { sender, _ ->
            val millis = measureTimeMillis { SettingsService.refreshSettings() }
            sender.sendMessage(SettingsCommandMessages.refreshed(sender.language(), SettingsService.settings.size, millis))
        }
    },
    PaperAdminAction("list", CorePermissions.Settings.ADMIN_LIST, "settings.admin.help.list") {
        anyExecutor { sender, _ ->
            if (SettingsService.settings.isEmpty()) {
                sender.sendTranslated(SettingsCommandMessages.NONE_KEY)
            } else {
                sender.sendMessage(SettingsCommandMessages.list(sender.language(), SettingsService.settingsByDeclaration()))
            }
        }
    },
)
