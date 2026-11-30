package dev.slne.surf.core.paper.essentials.command.minecraft

import com.destroystokyo.paper.profile.PlayerProfile
import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.arguments.AsyncPlayerProfileArgument
import dev.jorel.commandapi.executors.CommandArguments
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.CommonComponents
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.paper.command.executors.anyExecutorSuspend
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translatedPagination
import dev.slne.surf.core.core.client.i18n.unknownPageMessage
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.plugin
import java.util.concurrent.CompletableFuture
import kotlinx.coroutines.future.await
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.OfflinePlayer
import org.bukkit.command.CommandSender

/**
 * `/whitelist` after the vanilla 26.3 tree: `add|remove <targets>` (game profiles), `list`,
 * `reload`, `on|off`; like vanilla, players who are no longer allowed are kicked on `on`, `remove`
 * and `reload` while the whitelist is enforced. Additions: `toggle`, `status`, pages for `list`.
 */
fun whitelistCommand() = commandTree("whitelist") {
    withPermission(CorePermissions.Essentials.WHITELIST_COMMAND)
    literalArgument("on") {
        anyExecutor { executor, _ ->
            if (Bukkit.hasWhitelist()) {
                executor.sendTranslated("essentials.whitelist.already-enabled")
                return@anyExecutor
            }

            enableWhitelist(executor)
        }
    }

    literalArgument("off") {
        anyExecutor { executor, _ ->
            if (!Bukkit.hasWhitelist()) {
                executor.sendTranslated("essentials.whitelist.not-enabled")
                return@anyExecutor
            }

            disableWhitelist(executor)
        }
    }

    literalArgument("toggle") {
        anyExecutor { executor, _ ->
            if (Bukkit.hasWhitelist()) {
                disableWhitelist(executor)
            } else {
                enableWhitelist(executor)
            }
        }
    }

    literalArgument("status") {
        anyExecutor { executor, _ ->
            executor.sendTranslated(
                if (Bukkit.hasWhitelist()) "essentials.whitelist.status-enabled" else "essentials.whitelist.status-disabled"
            )
        }
    }

    literalArgument("reload") {
        anyExecutor { executor, _ ->
            Bukkit.reloadWhitelist()
            executor.sendTranslated("essentials.whitelist.reloaded")
            kickUnlistedPlayers()
        }
    }

    literalArgument("add") {
        argument(AsyncPlayerProfileArgument("targets")) {
            anyExecutorSuspend { executor, args ->
                val added = args.awaitProfiles("targets")
                    .mapNotNull { profile -> profile.id?.let { Bukkit.getOfflinePlayer(it) } }
                    .filterNot { it.isWhitelisted }
                    .onEach { it.isWhitelisted = true }

                if (added.isEmpty()) {
                    executor.sendTranslated("essentials.whitelist.already-listed")
                    return@anyExecutorSuspend
                }

                added.forEach { offlinePlayer ->
                    executor.sendTranslated("essentials.whitelist.added", "player" to offlinePlayer.displayName())
                }
            }
        }
    }

    literalArgument("remove") {
        argument(AsyncPlayerProfileArgument("targets")) {
            anyExecutorSuspend { executor, args ->
                val removed = args.awaitProfiles("targets")
                    .mapNotNull { profile -> profile.id?.let { Bukkit.getOfflinePlayer(it) } }
                    .filter { it.isWhitelisted }
                    .onEach { it.isWhitelisted = false }

                if (removed.isEmpty()) {
                    executor.sendTranslated("essentials.whitelist.not-listed")
                    return@anyExecutorSuspend
                }

                removed.forEach { offlinePlayer ->
                    executor.sendTranslated("essentials.whitelist.removed", "player" to offlinePlayer.displayName())
                }
                kickUnlistedPlayers()
            }
        }
    }

    literalArgument("list") {
        anyExecutor { executor, _ -> listWhitelist(executor, 1) }
        integerArgument("page", min = 1) {
            anyExecutor { executor, args -> listWhitelist(executor, args["page"] as Int) }
        }
    }
}

@Suppress("UNCHECKED_CAST")
private suspend fun CommandArguments.awaitProfiles(nodeName: String): List<PlayerProfile> {
    val future = get(nodeName) as CompletableFuture<List<PlayerProfile>>
    return try {
        future.await()
    } catch (e: RuntimeException) {
        throw e.cause ?: e
    }
}

private fun OfflinePlayer.displayName() = name ?: uniqueId.toString()

private fun enableWhitelist(executor: CommandSender) {
    Bukkit.setWhitelist(true)
    executor.sendTranslated("essentials.whitelist.enabled")
    kickUnlistedPlayers()
}

private fun disableWhitelist(executor: CommandSender) {
    Bukkit.setWhitelist(false)
    executor.sendTranslated("essentials.whitelist.disabled")
}

/**
 * Vanilla `MinecraftServer.kickUnlistedPlayers`: while the whitelist is on and enforced, every
 * online player who is neither whitelisted nor an operator is kicked.
 */
private fun kickUnlistedPlayers() {
    if (!Bukkit.hasWhitelist() || !Bukkit.isWhitelistEnforced()) return

    val whitelisted = Bukkit.getWhitelistedPlayers().mapTo(HashSet()) { it.uniqueId }
    for (player in Bukkit.getOnlinePlayers()) {
        if (player.isOp || player.uniqueId in whitelisted) continue
        player.scheduler.run(plugin, {
            player.kick(Component.translatable("multiplayer.disconnect.not_whitelisted"))
        }, null)
    }
}

private fun listWhitelist(executor: CommandSender, page: Int) {
    executor.sendTranslated("essentials.whitelist.loading")

    plugin.launch {
        val whitelistedPlayers =
            Bukkit.getWhitelistedPlayers().sortedByDescending { it.isOnline }

        if (whitelistedPlayers.isEmpty()) {
            executor.sendTranslated("essentials.whitelist.empty")
            return@launch
        }

        val language = executor.language()
        unknownPageMessage(language, page, whitelistedPlayers.size)?.let {
            executor.sendMessage(it)
            return@launch
        }

        val pagination = translatedPagination<OfflinePlayer>(language) {
            title {
                append(SurfTranslations.translate(language, "essentials.whitelist.title", "count" to whitelistedPlayers.size))
            }
            rowRenderer { row, _ ->
                listOf(
                    buildText {
                        append(CommonComponents.EM_DASH)
                        appendSpace()
                        append(
                            SurfTranslations.translate(
                                language,
                                if (row.isOnline) "essentials.whitelist.entry-online" else "essentials.whitelist.entry-offline",
                                "player" to row.displayName(),
                            )
                        )
                    }
                )
            }
        }

        executor.sendMessage(pagination.renderComponent(whitelistedPlayers, page))
    }
}
