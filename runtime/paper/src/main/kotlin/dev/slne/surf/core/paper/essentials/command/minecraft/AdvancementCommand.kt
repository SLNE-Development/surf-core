package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.joinToComponent
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.argument.advancementCriterionArgument
import dev.slne.surf.core.paper.essentials.command.targetPlaceholders
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.advancement.Advancement
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

/** Vanilla's selection modes of `advancement grant|revoke`. */
internal enum class AdvancementMode(val literal: String, val parents: Boolean, val children: Boolean) {
    ONLY("only", false, false),
    THROUGH("through", true, true),
    FROM("from", false, true),
    UNTIL("until", true, false),
}

/**
 * The advancements a mode selects around [node], in vanilla's order: the parents (nearest first),
 * the node itself, then all descendants breadth-first.
 */
internal fun <T> selectAdvancements(
    node: T,
    mode: AdvancementMode,
    parentOf: (T) -> T?,
    childrenOf: (T) -> Collection<T>,
): List<T> = buildList {
    if (mode.parents) {
        var parent = parentOf(node)
        while (parent != null) {
            add(parent)
            parent = parentOf(parent)
        }
    }

    add(node)

    if (mode.children) {
        val queue = ArrayDeque(childrenOf(node))
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            add(current)
            queue.addAll(childrenOf(current))
        }
    }
}

private enum class AdvancementAction(val literal: String) { GRANT("grant"), REVOKE("revoke") }

fun advancementCommand() = commandTree("advancement") {
    withPermission(CorePermissions.Essentials.ADVANCEMENT_COMMAND)

    for (action in AdvancementAction.entries) {
        literalArgument(action.literal) {
            entitySelectorArgumentManyPlayers("targets") {
                literalArgument("everything") {
                    anyExecutor { executor, args ->
                        val targets: Collection<Player> by args
                        // Collected once, so every player gets every advancement.
                        val advancements = Bukkit.advancementIterator().asSequence().toList()
                        applyAdvancements(executor, action, targets, advancements)
                    }
                }

                for (mode in AdvancementMode.entries) {
                    literalArgument(mode.literal) {
                        advancementArgument("advancement") {
                            modeExecutor(action, mode)

                            if (mode == AdvancementMode.ONLY) {
                                advancementCriterionArgument("criterion") {
                                    criterionExecutor(action)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // essentials addition: show the progress of one advancement.
    literalArgument("query") {
        entitySelectorArgumentOnePlayer("target") {
            advancementArgument("advancement") {
                anyExecutor { executor, args ->
                    val target: Player by args
                    val advancement: Advancement by args
                    val progress = target.getAdvancementProgress(advancement)
                    val placeholders = arrayOf<Pair<String, Any?>>(
                        "player" to target.name,
                        "advancement" to advancement.key.toString(),
                    )

                    if (progress.isDone) {
                        executor.sendTranslated("essentials.advancement.query-done", *placeholders)
                        return@anyExecutor
                    }

                    if (progress.awardedCriteria.isEmpty()) {
                        executor.sendTranslated("essentials.advancement.query-not-started", *placeholders)
                        return@anyExecutor
                    }

                    val hover = executor.translate(
                        "essentials.advancement.query-progress-hover",
                        "done" to progress.awardedCriteria.size,
                        "total" to progress.awardedCriteria.size + progress.remainingCriteria.size,
                        "awarded" to progress.awardedCriteria.joinToComponent { Component.text(it, Colors.VARIABLE_VALUE) },
                        "remaining" to progress.remainingCriteria.joinToComponent { Component.text(it, Colors.VARIABLE_VALUE) },
                    )
                    executor.sendMessage(
                        executor.translate("essentials.advancement.query-partial", *placeholders).hoverEvent(hover)
                    )
                }
            }
        }
    }
}

private fun Argument<*>.modeExecutor(action: AdvancementAction, mode: AdvancementMode) {
    anyExecutor { executor, args ->
        val targets: Collection<Player> by args
        val advancement: Advancement by args
        val advancements = selectAdvancements(advancement, mode, { it.parent }, { it.children })
        applyAdvancements(executor, action, targets, advancements)
    }
}

private fun Argument<*>.criterionExecutor(action: AdvancementAction) {
    anyExecutor { executor, args ->
        val targets: Collection<Player> by args
        val advancement: Advancement by args
        val criterion: String by args

        val changed = targets.filter {
            val progress = it.getAdvancementProgress(advancement)
            when (action) {
                AdvancementAction.GRANT -> progress.awardCriteria(criterion)
                AdvancementAction.REVOKE -> progress.revokeCriteria(criterion)
            }
        }

        if (changed.isEmpty()) {
            executor.sendTranslated(
                if (action == AdvancementAction.GRANT) "essentials.advancement.criterion-already-granted"
                else "essentials.advancement.criterion-not-granted",
                "criterion" to criterion,
            )
            return@anyExecutor
        }

        executor.sendTranslated(
            if (action == AdvancementAction.GRANT) "essentials.advancement.criterion-granted"
            else "essentials.advancement.criterion-revoked",
            *targetPlaceholders(executor.language(), changed),
            "criterion" to criterion,
        )
    }
}

/**
 * Grants or revokes [advancements] for every target. Players who already have (or lack) them are no
 * error: only when nothing changed at all an info is shown.
 */
private fun applyAdvancements(
    executor: CommandSender,
    action: AdvancementAction,
    targets: Collection<Player>,
    advancements: List<Advancement>,
) {
    val changedPlayers = mutableListOf<Player>()
    var changedAdvancements = 0

    for (player in targets) {
        var playerChanged = false
        for (advancement in advancements) {
            val progress = player.getAdvancementProgress(advancement)
            val criteria = when (action) {
                AdvancementAction.GRANT -> progress.remainingCriteria
                AdvancementAction.REVOKE -> progress.awardedCriteria
            }.toList()
            if (criteria.isEmpty()) continue

            criteria.forEach {
                when (action) {
                    AdvancementAction.GRANT -> progress.awardCriteria(it)
                    AdvancementAction.REVOKE -> progress.revokeCriteria(it)
                }
            }
            changedAdvancements++
            playerChanged = true
        }
        if (playerChanged) changedPlayers += player
    }

    if (changedPlayers.isEmpty()) {
        executor.sendTranslated(
            if (action == AdvancementAction.GRANT) "essentials.advancement.already-granted"
            else "essentials.advancement.none-granted"
        )
        return
    }

    executor.sendTranslated(
        if (action == AdvancementAction.GRANT) "essentials.advancement.granted" else "essentials.advancement.revoked",
        *targetPlaceholders(executor.language(), changedPlayers),
        "advancements" to changedAdvancements,
    )
}
