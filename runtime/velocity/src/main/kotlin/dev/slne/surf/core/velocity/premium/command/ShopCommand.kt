package dev.slne.surf.core.velocity.premium.command

import kotlinx.coroutines.future.await
import com.velocitypowered.api.proxy.Player
import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.stringArgument
import dev.slne.surf.api.core.luckperms.LuckPermsAccess
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.velocity.command.executors.playerExecutorSuspend
import dev.slne.surf.core.core.client.i18n.formatDuration
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.velocity.plugin
import dev.slne.surf.core.velocity.premium.config.premiumConfig
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.luckperms.api.model.user.User
import net.luckperms.api.node.NodeType

private const val PLAYER_ARGUMENT = "player"

fun premiumCommand() {
    commandTree("premium", CommandTree::configureShopCommand)
}

private fun CommandTree.configureShopCommand() {
    withPermission(CorePermissions.Premium.COMMAND_PREMIUM)

    playerExecutorSuspend { player, _ ->
        val user = LuckPermsAccess.loadUser(player.uniqueId)
        player.sendPremiumStatus(user)
    }

    stringArgument(PLAYER_ARGUMENT) {
        withPermission(CorePermissions.Premium.COMMAND_PREMIUM_OTHERS)
        replaceSuggestions(ArgumentSuggestions.stringCollection {
            plugin.proxy.allPlayers.map(Player::getUsername)
        })

        playerExecutorSuspend { player, args ->
            val targetName = args.getUnchecked<String>(PLAYER_ARGUMENT) ?: return@playerExecutorSuspend
            val targetUniqueId = LuckPermsAccess.luckperms.userManager.lookupUniqueId(targetName).await()

            if (targetUniqueId == null) {
                player.sendTranslated("premium.status.player-not-found", "player" to targetName)
                return@playerExecutorSuspend
            }

            val user = LuckPermsAccess.loadUser(targetUniqueId)
            player.sendPremiumStatus(user, targetName)
        }
    }
}

private fun Player.sendPremiumStatus(
    user: User,
    targetName: String? = null,
) {
    val config = premiumConfig
    val language = language()
    val priority = user.findPremiumBenefit(config.priorityGroup)
    val premium = user.findPremiumBenefit(config.premiumGroup)

    val benefits = arrayOf(
        "priority-state" to priority.state(language),
        "priority-remaining" to priority.remaining(language),
        "premium-state" to premium.state(language),
        "premium-remaining" to premium.remaining(language),
    )

    if (targetName == null) {
        val shop = Component.text(config.shopUrl, Colors.VARIABLE_VALUE).clickEvent(ClickEvent.openUrl(config.shopUrl))
        sendTranslated("premium.status.own", *benefits, "shop" to shop)
    } else {
        sendTranslated("premium.status.other", *benefits, "player" to targetName)
    }
}

private data class PremiumBenefit(
    val active: Boolean,
    val permanent: Boolean,
    val remaining: Duration?,
) {
    fun state(language: String): Component =
        SurfTranslations.translate(language, if (active) "premium.status.active" else "premium.status.inactive")

    fun remaining(language: String): Component = when {
        !active -> SurfTranslations.translate(language, "premium.status.not-applicable")
        permanent -> SurfTranslations.translate(language, "premium.status.permanent")
        remaining != null -> remaining.formatDuration(language)
        else -> SurfTranslations.translate(language, "premium.status.unknown")
    }

    companion object {
        val INACTIVE = PremiumBenefit(active = false, permanent = false, remaining = null)
    }
}

private fun User.findPremiumBenefit(groupName: String): PremiumBenefit {
    val matchingNodes = resolveInheritedNodes(NodeType.INHERITANCE, queryOptions)
        .filter { node -> node.groupName.equals(groupName, ignoreCase = true) }

    if (matchingNodes.none()) {
        return PremiumBenefit.INACTIVE
    }

    if (matchingNodes.any { node -> !node.hasExpiry() }) {
        return PremiumBenefit(active = true, permanent = true, remaining = null)
    }

    val expiry = matchingNodes
        .mapNotNull { node -> node.expiry }
        .maxOrNull()
        ?: return PremiumBenefit.INACTIVE

    val remainingMillis = expiry.toEpochMilli() - System.currentTimeMillis()
    if (remainingMillis <= 0L) {
        return PremiumBenefit.INACTIVE
    }

    return PremiumBenefit(
        active = true,
        permanent = false,
        remaining = remainingMillis.milliseconds,
    )
}
