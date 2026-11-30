package dev.slne.surf.core.velocity.premium.command

import com.velocitypowered.api.proxy.Player
import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.stringArgument
import dev.slne.surf.api.core.luckperms.LuckPermsAccess
import dev.slne.surf.api.core.messages.Colors.Companion.SPACER
import dev.slne.surf.api.core.messages.CommonComponents
import dev.slne.surf.api.core.messages.adventure.clickOpensUrl
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.api.velocity.command.executors.playerExecutorSuspend
import dev.slne.surf.core.velocity.premium.plugin
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.luckperms.api.model.user.User
import net.luckperms.api.node.NodeType

private const val SHOP_URL = "https://server.castcrafter.de/shop"
private const val PRIORITY_GROUP = "priority"
private const val PREMIUM_GROUP = "premium"
private const val VIEW_OTHERS_PERMISSION = "surf.premium.command.others"
private const val PLAYER_ARGUMENT = "player"
private const val SEPARATOR = "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"

fun premiumCommand() {
    commandTree("premium", CommandTree::configureShopCommand)
}

private fun CommandTree.configureShopCommand() {
    playerExecutorSuspend { player, _ ->
        val user = LuckPermsAccess.loadUser(player.uniqueId)
        player.sendPremiumStatus(user)
    }

    stringArgument(PLAYER_ARGUMENT) {
        withPermission(VIEW_OTHERS_PERMISSION)
        replaceSuggestions(ArgumentSuggestions.stringCollection {
            plugin.proxy.allPlayers.map(Player::getUsername)
        })

        playerExecutorSuspend { player, args ->
            val targetName = args.getUnchecked<String>(PLAYER_ARGUMENT) ?: return@playerExecutorSuspend
            val targetUniqueId = LuckPermsAccess.luckperms.userManager.lookupUniqueId(targetName).join()

            if (targetUniqueId == null) {
                player.sendText {
                    error("Spieler ")
                    variableValue(targetName)
                    error(" wurde nicht gefunden.")
                }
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
    val priority = user.findPremiumBenefit(PRIORITY_GROUP)
    val premium = user.findPremiumBenefit(PREMIUM_GROUP)

    sendText {
        darkSpacer(SEPARATOR, TextDecoration.STRIKETHROUGH)
        appendNewline()
        primary(" Aktive Vorteile", TextDecoration.BOLD)
        if (targetName != null) {
            spacer(" von ")
            variableValue(targetName)
        }
        appendNewline()
        appendNewline()
        appendBenefit("Priority Queue", priority)
        appendNewline()
        appendTimeRemaining(priority)
        appendNewline()
        appendNewline()
        appendBenefit("Premium", premium)
        appendNewline()
        appendTimeRemaining(premium)
        appendNewline()
        appendNewline()
        if (targetName == null) {
            info(" Verlängere deine Vorteile unter: ")
            appendNewline()
            append {
                appendSpace()
                variableValue(SHOP_URL)
                clickOpensUrl(SHOP_URL)
            }
            appendNewline()
        }
        darkSpacer(SEPARATOR, TextDecoration.STRIKETHROUGH)
    }
}

private data class PremiumBenefit(
    val active: Boolean,
    val permanent: Boolean,
    val remaining: Duration?,
) {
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

private fun SurfComponentBuilder.appendBenefit(
    name: String,
    benefit: PremiumBenefit,
) {
    spacer("   ")
    variableKey(name)
    spacer(": ")

    if (benefit.active) {
        success("Aktiv")
    } else {
        error("Inaktiv")
    }
}

private fun SurfComponentBuilder.appendTimeRemaining(
    benefit: PremiumBenefit,
) {
    spacer("   ")
    spacer("Zeit verbleibend")
    spacer(": ")

    when {
        !benefit.active -> variableValue("N/A")
        benefit.permanent -> variableValue("Permanent")
        benefit.remaining != null -> append(
            CommonComponents.formatTime(
                time = benefit.remaining,
                showSeconds = false,
                shortForms = true,
                separator = Component.text(" ", SPACER),
            )
        )
        else -> variableValue("-")
    }
}
