package dev.slne.surf.core.velocity.i18n

import com.google.auto.service.AutoService
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.GreedyStringArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.core.api.i18n.event.PlayerLanguageChangeEvent
import dev.slne.surf.core.core.client.i18n.I18nAdminCommands
import dev.slne.surf.core.core.client.i18n.I18nPlatform
import dev.slne.surf.core.core.client.i18n.PlayerLanguageTracker
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.player.LocalPlayers
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.command.VelocityAdminAction
import dev.slne.surf.core.velocity.command.anyExecutorSuspend
import dev.slne.surf.core.velocity.command.reply
import dev.slne.surf.core.velocity.plugin
import java.util.*
import kotlin.jvm.optionals.getOrNull

/**
 * The translations on the proxy (`docs/translations.md`): loads them before the other features,
 * follows the change bus, fires [PlayerLanguageChangeEvent] and adds `/surfcorevelocity i18n reload|set`.
 */
object I18nVelocityFeature : VelocityFeature {
    override val id = "i18n"

    override suspend fun onLoad() {
        SurfTranslations.load(plugin.dataPath)
    }

    override suspend fun onEnable() {
        SurfTranslations.connectChangeBus()
        PlayerLanguageTracker.connect()
        plugin.eventManager.register(plugin, ClientLocaleListener)
    }

    override fun adminActions() = listOf(
        VelocityAdminAction("reload", CorePermissions.I18n.ADMIN_RELOAD, I18nAdminCommands.RELOAD_DESCRIPTION) {
            anyExecutorSuspend { sender, _ ->
                sender.reply(I18nAdminCommands.reload(sender.language()))
            }
        },
        VelocityAdminAction(
            "set",
            CorePermissions.I18n.ADMIN_SET,
            I18nAdminCommands.SET_DESCRIPTION,
            I18nAdminCommands.SET_ARGUMENTS
        ) {
            withArguments(
                StringArgument("language").replaceSuggestions(
                    ArgumentSuggestions.strings { I18nAdminCommands.languageSuggestions.toTypedArray() }
                ),
                StringArgument("key").replaceSuggestions(
                    ArgumentSuggestions.strings { info -> I18nAdminCommands.keySuggestions(info.currentArg).toTypedArray() }
                ),
                GreedyStringArgument("text"),
            )
            anyExecutorSuspend { sender, args ->
                val language: String by args
                val key: String by args
                val text: String by args
                sender.reply(I18nAdminCommands.set(sender.language(), language, key, text))
            }
        },
    )
}

@AutoService(I18nPlatform::class)
class VelocityI18nPlatform : I18nPlatform {
    override fun clientLocale(uuid: UUID): Locale? = plugin.proxy.getPlayer(uuid).getOrNull()?.effectiveLocale
}

@AutoService(LocalPlayers::class)
class VelocityLocalPlayers : LocalPlayers {
    override fun audience(uuid: UUID) = plugin.proxy.getPlayer(uuid).getOrNull()
}
