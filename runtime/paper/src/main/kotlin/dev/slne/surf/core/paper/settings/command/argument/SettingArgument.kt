package dev.slne.surf.core.paper.settings.command.argument

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.NamespacedKeyArgument
import dev.slne.surf.core.api.settings.setting.Setting
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.client.settings.command.SettingsCommandMessages
import dev.slne.surf.core.core.client.settings.service.SettingsService
import org.bukkit.NamespacedKey

/**
 * A registered setting, typed as its namespaced key (`chat:pings`). A word argument would stop at
 * the `:`, so the key is read as a resource location and resolved by
 * [SettingsService.findSettingByInput].
 */
class SettingArgument(nodeName: String) :
    CustomArgument<Setting, NamespacedKey>(NamespacedKeyArgument(nodeName), { info ->
        SettingsService.findSettingByInput(info.input)
            ?: throw CustomArgumentException.fromAdventureComponent(
                info.sender.translate(SettingsCommandMessages.NOT_FOUND_KEY)
            )
    }) {
    init {
        this.replaceSuggestions(
            ArgumentSuggestions.stringCollection { info ->
                SettingsService.suggestSettingNames(info.currentArg.orEmpty())
            }
        )
    }
}

inline fun CommandTree.settingArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandTree = then(
    SettingArgument(nodeName).setOptional(optional).apply(block)
)

inline fun Argument<*>.settingArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): Argument<*> = then(
    SettingArgument(nodeName).setOptional(optional).apply(block)
)

inline fun CommandAPICommand.settingArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandAPICommand =
    withArguments(SettingArgument(nodeName).setOptional(optional).apply(block))
