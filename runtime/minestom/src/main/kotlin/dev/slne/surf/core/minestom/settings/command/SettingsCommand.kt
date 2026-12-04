package dev.slne.surf.core.minestom.settings.command

import dev.slne.surf.api.minestom.command.argument.MultiLiteralArgument
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.commandAPICommand
import dev.slne.surf.api.minestom.command.dsl.playerExecutor
import dev.slne.surf.api.minestom.command.dsl.subcommand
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
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import dev.slne.surf.core.minestom.command.anyExecutorSuspend
import dev.slne.surf.core.minestom.command.helpExecutor
import dev.slne.surf.core.minestom.command.toggleArgument
import dev.slne.surf.core.minestom.settings.command.argument.SettingArgument
import dev.slne.surf.core.minestom.settings.menu.openSettingsMenu
import kotlin.system.measureTimeMillis

private const val SETTING = "setting"
private const val STATE = "state"

/**
 * `/settings` opens the menu; `/settings help|toggle|info` work without it.
 */
fun settingsCommand() = commandAPICommand("settings") {
    withPermission(CorePermissions.Settings.COMMAND_SETTINGS)

    playerExecutor { player, _ -> player.openSettingsMenu() }

    withSubcommand(subcommand("help") { helpExecutor(settingsCommandHelp) })

    withSubcommand(subcommand("toggle") {
        withPermission(CorePermissions.Settings.COMMAND_TOGGLE)
        withArguments(SettingArgument(SETTING))
        toggleArgument(STATE, optional = true)

        playerExecutor { player, args ->
            val setting: Setting = args.get(SETTING)
            val state = args.getOptional<Boolean>(STATE)

            if (!setting.isBoolean()) {
                player.sendTranslated(SettingsCommandMessages.BOOLEAN_ONLY_KEY)
                return@playerExecutor
            }

            val value = if (state != null) {
                SettingsCommandActions.set(player.uuid, player, setting, state)
            } else {
                SettingsCommandActions.toggle(player.uuid, player, setting) ?: return@playerExecutor
            }
            player.sendMessage(SettingsCommandMessages.changed(player.language(), setting.name, value))
        }
    })

    withSubcommand(subcommand("info") {
        withPermission(CorePermissions.Settings.COMMAND_INFO)
        withArguments(SettingArgument(SETTING))

        playerExecutor { player, args ->
            val setting: Setting = args.get(SETTING)
            player.sendMessage(
                SettingsCommandMessages.info(player.language(), setting.name, SettingsCommandActions.get(player.uuid, setting))
            )
        }
    })
}

/**
 * `/language <deutsch|english|auto>` sets the language of the sender's texts.
 */
fun languageCommand() = commandAPICommand("language") {
    withPermission(CorePermissions.Settings.COMMAND_LANGUAGE)
    withArguments(MultiLiteralArgument(LanguageCommand.ARGUMENT, *LanguageCommand.LITERALS))

    playerExecutor { player, args ->
        val override = LanguageOverride.byDisplayName(args.get<String>(LanguageCommand.ARGUMENT)) ?: return@playerExecutor
        player.sendMessage(LanguageCommand.set(player.uuid, player, override))
    }
}

/**
 * The actions of `/surfcore settings`.
 */
fun settingsAdminActions() = listOf(
    MinestomAdminAction("refresh", CorePermissions.Settings.ADMIN_REFRESH, "settings.admin.help.refresh") {
        anyExecutorSuspend { sender, _ ->
            val millis = measureTimeMillis { SettingsService.refreshSettings() }
            sender.sendMessage(SettingsCommandMessages.refreshed(sender.language(), SettingsService.settings.size, millis))
        }
    },
    MinestomAdminAction("list", CorePermissions.Settings.ADMIN_LIST, "settings.admin.help.list") {
        anyExecutor { sender, _ ->
            if (SettingsService.settings.isEmpty()) {
                sender.sendTranslated(SettingsCommandMessages.NONE_KEY)
            } else {
                sender.sendMessage(SettingsCommandMessages.list(sender.language(), SettingsService.settingsByDeclaration()))
            }
        }
    },
)
