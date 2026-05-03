package dev.slne.surf.premium.velocity.command

import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.withAliases
import dev.slne.surf.api.core.luckperms.LuckPermsAccess
import dev.slne.surf.api.core.messages.adventure.clickOpensUrl
import dev.slne.surf.api.core.messages.adventure.darkSpacer
import dev.slne.surf.api.core.messages.adventure.error
import dev.slne.surf.api.core.messages.adventure.info
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.messages.adventure.spacer
import dev.slne.surf.api.core.messages.adventure.success
import dev.slne.surf.api.core.messages.adventure.variableValue
import dev.slne.surf.api.velocity.command.executors.playerExecutorSuspend
import net.kyori.adventure.text.format.TextDecoration
import net.luckperms.api.model.user.User
import net.luckperms.api.node.NodeType
import java.time.Duration
import java.time.Instant

private const val SHOP_URL = "https://castcrafter.de/shop"
private const val PRIORITY_GROUP = "priority"
private const val PREMIUM_GROUP = "premium"

fun shopCommand() = commandTree("shop") {
    withAliases("premium")

    playerExecutorSuspend { player, _ ->
        val user = LuckPermsAccess.loadUser(player.uniqueId)
        val priority = user.findPremiumBenefit(PRIORITY_GROUP)
        val premium = user.findPremiumBenefit(PREMIUM_GROUP)

        player.sendText {
            darkSpacer("━━━━━━━━━━━━━━━━━━━━", TextDecoration.STRIKETHROUGH)
            appendNewline()
            info("Aktive Vorteile")
            appendNewline()
            appendNewline()
            appendNewline()
            appendNewline()
            appendBenefit("Priority Queue", priority)
            appendNewline()
            appendTimeRemaining(priority)
            appendNewline()
            appendNewline()
            appendNewline()
            appendNewline()
            appendBenefit("Premium", premium)
            appendNewline()
            appendTimeRemaining(premium)
            appendNewline()
            appendNewline()
            appendNewline()
            appendNewline()
            info("Verlängere deine Vorteile unter: ")
            appendNewline()
            append {
                variableValue(SHOP_URL)
                clickOpensUrl(SHOP_URL)
            }
            appendNewline()
            darkSpacer("━━━━━━━━━━━━━━━━━━━━", TextDecoration.STRIKETHROUGH)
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

    val now = Instant.now()
    if (!expiry.isAfter(now)) {
        return PremiumBenefit.INACTIVE
    }

    return PremiumBenefit(
        active = true,
        permanent = false,
        remaining = Duration.between(now, expiry),
    )
}

private fun dev.slne.surf.api.core.messages.adventure.SurfComponentBuilder.appendBenefit(
    name: String,
    benefit: PremiumBenefit,
) {
    spacer("» ")
    info(name)
    spacer(": ")

    if (benefit.active) {
        success("Aktiv")
    } else {
        error("Inaktiv")
    }
}

private fun dev.slne.surf.api.core.messages.adventure.SurfComponentBuilder.appendTimeRemaining(
    benefit: PremiumBenefit,
) {
    spacer("» ")
    info("Zeit verbleibend")
    spacer(": ")

    when {
        !benefit.active -> error("-")
        benefit.permanent -> variableValue("Permanent")
        else -> variableValue(benefit.remaining?.formatRemainingTime() ?: "-")
    }
}

private fun Duration.formatRemainingTime(): String {
    val days = toDays()
    val hours = minusDays(days).toHours()
    val minutes = minusDays(days).minusHours(hours).toMinutes()

    return buildString {
        if (days > 0) append("${days}d ")
        if (hours > 0 || days > 0) append("${hours}h ")
        append("${minutes}m")
    }
}
