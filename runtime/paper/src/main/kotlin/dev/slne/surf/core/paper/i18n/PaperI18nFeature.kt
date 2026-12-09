package dev.slne.surf.core.paper.i18n

import com.github.shynixn.mccoroutine.folia.entityDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import com.google.auto.service.AutoService
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.GreedyStringArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.api.paper.event.register
import dev.slne.surf.core.api.i18n.event.PlayerLanguageChangeEvent
import dev.slne.surf.core.core.client.i18n.I18nAdminCommands
import dev.slne.surf.core.core.client.i18n.I18nPlatform
import dev.slne.surf.core.core.client.i18n.PlayerLanguageTracker
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.reply
import dev.slne.surf.core.paper.plugin
import java.util.*
import org.bukkit.Bukkit

/**
 * The translations of every feature (`docs/translations.md`): loads them before the other features,
 * follows the change bus, fires [PlayerLanguageChangeEvent] and adds `/surfcore i18n reload|set`.
 */
object PaperI18nFeature : PaperFeature {
    override val name = "i18n"

    override suspend fun onLoad() {
        SurfTranslations.load(plugin.dataPath)
    }

    override suspend fun onEnable() {
        SurfTranslations.connectChangeBus()
        PlayerLanguageTracker.connect()
        ClientLocaleListener.register()
    }

    override fun adminActions() = listOf(
        PaperAdminAction("reload", CorePermissions.I18n.ADMIN_RELOAD, I18nAdminCommands.RELOAD_DESCRIPTION) {
            anyExecutorSuspend { sender, _ ->
                sender.reply(I18nAdminCommands.reload(sender.language()))
            }
        },
        PaperAdminAction(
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
class PaperI18nPlatform : I18nPlatform {
    override fun clientLocale(uuid: UUID): Locale? = Bukkit.getPlayer(uuid)?.locale()

    /** Fired on the player's entity thread; dropped if they left this server meanwhile. */
    override fun callLanguageChangeEvent(event: PlayerLanguageChangeEvent) {
        val player = Bukkit.getPlayer(event.playerUuid) ?: return

        plugin.launch(plugin.entityDispatcher(player)) {
            if (player.isOnline) {
                event.call()
            }
        }
    }
}
