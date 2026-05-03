package dev.slne.surf.premium.velocity.command

import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.slne.surf.api.core.luckperms.LuckPermsAccess
import dev.slne.surf.api.core.messages.Colors.Companion.SPACER
import dev.slne.surf.api.core.messages.CommonComponents
import dev.slne.surf.api.core.messages.adventure.clickOpensUrl
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.api.velocity.command.executors.playerExecutorSuspend
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.luckperms.api.model.user.User
import net.luckperms.api.node.NodeType
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val SHOP_URL = "https://server.castcrafter.de/shop"
private const val PRIORITY_GROUP = "priority"
private const val PREMIUM_GROUP = "premium"

fun shopCommand() {
    commandTree("shop", CommandTree::configureShopCommand)
    commandTree("premium", CommandTree::configureShopCommand)
}

private fun CommandTree.configureShopCommand() {
    playerExecutorSuspend { player, _ ->
        val user = LuckPermsAccess.loadUser(player.uniqueId)
        val priority = user.findPremiumBenefit(PRIORITY_GROUP)
        val premium = user.findPremiumBenefit(PREMIUM_GROUP)

        player.sendText {
            darkSpacer("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━", TextDecoration.STRIKETHROUGH)
            appendNewline()
            primary(" Aktive Vorteile", TextDecoration.BOLD)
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
            info(" Verlängere deine Vorteile unter: ")
            appendNewline()
            append {
                appendSpace()
                variableValue(SHOP_URL)
                clickOpensUrl(SHOP_URL)
            }
            appendNewline()
            darkSpacer("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━", TextDecoration.STRIKETHROUGH)
        }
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
