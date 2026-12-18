package dev.slne.surf.core.minestom.i18n

import com.google.auto.service.AutoService
import dev.slne.surf.api.minestom.command.argument.GreedyStringArgument
import dev.slne.surf.api.minestom.command.argument.StringArgument
import dev.slne.surf.api.minestom.command.suggestion.ArgumentSuggestions
import dev.slne.surf.api.minestom.extension.ConnectionManager
import dev.slne.surf.core.api.i18n.event.PlayerLanguageChangeEvent
import dev.slne.surf.core.core.client.i18n.I18nAdminCommands
import dev.slne.surf.core.core.client.i18n.I18nPlatform
import dev.slne.surf.core.core.client.i18n.PlayerLanguageTracker
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.player.LocalPlayers
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.SurfCoreMinestomPlugin
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import dev.slne.surf.core.minestom.command.anyExecutorSuspend
import dev.slne.surf.core.minestom.command.reply
import java.util.*
import net.minestom.server.MinecraftServer
import net.minestom.server.event.player.PlayerSettingsChangeEvent

/**
 * The translations of every feature (`docs/translations.md`): loads them before the other features,
 * follows the change bus, fires [PlayerLanguageChangeEvent] and adds `/surfcore i18n reload|set`.
 */
object I18nMinestomFeature : MinestomFeature {
    override val id = "i18n"

    override suspend fun onLoad() {
        SurfTranslations.load(SurfCoreMinestomPlugin.dataDirectory)
    }

    override suspend fun onEnable() {
        SurfTranslations.connectChangeBus()
        PlayerLanguageTracker.connect()
        // Minestom stores the new settings before firing, so the player's locale is the new one.
        MinecraftServer.getGlobalEventHandler().addListener(PlayerSettingsChangeEvent::class.java) { event ->
            PlayerLanguageTracker.onClientLocaleChanged(event.player.uuid, event.player.locale)
        }
    }

    override fun adminActions() = listOf(
        MinestomAdminAction("reload", CorePermissions.I18n.ADMIN_RELOAD, I18nAdminCommands.RELOAD_DESCRIPTION) {
            anyExecutorSuspend { sender, _ ->
                sender.reply(I18nAdminCommands.reload(sender.language()))
            }
        },
        MinestomAdminAction(
            "set",
            CorePermissions.I18n.ADMIN_SET,
            I18nAdminCommands.SET_DESCRIPTION,
            I18nAdminCommands.SET_ARGUMENTS
        ) {
            withArguments(
                StringArgument("language").replaceSuggestions(
                    ArgumentSuggestions.strings { I18nAdminCommands.languageSuggestions }
                ),
                StringArgument("key").replaceSuggestions(
                    ArgumentSuggestions.strings { info -> I18nAdminCommands.keySuggestions(info.currentArg) }
                ),
                GreedyStringArgument("text"),
            )
            anyExecutorSuspend { sender, args ->
                val language = args.get<String>("language")
                val key = args.get<String>("key")
                val text = args.get<String>("text")
                sender.reply(I18nAdminCommands.set(sender.language(), language, key, text))
            }
        },
    )
}

@AutoService(I18nPlatform::class)
class MinestomI18nPlatform : I18nPlatform {
    override fun clientLocale(uuid: UUID): Locale? = ConnectionManager.getOnlinePlayerByUuid(uuid)?.locale
}

@AutoService(LocalPlayers::class)
class MinestomLocalPlayers : LocalPlayers {
    override fun audience(uuid: UUID) = ConnectionManager.getOnlinePlayerByUuid(uuid)
}
