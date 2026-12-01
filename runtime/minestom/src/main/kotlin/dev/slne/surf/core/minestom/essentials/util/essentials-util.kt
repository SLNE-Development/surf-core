package dev.slne.surf.core.minestom.essentials.util

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.minestom.command.failCommand
import net.kyori.adventure.text.Component
import net.minestom.server.MinecraftServer
import net.minestom.server.command.CommandSender
import net.minestom.server.entity.Entity
import net.minestom.server.entity.LivingEntity
import net.minestom.server.entity.Player
import net.minestom.server.instance.Instance
import net.minestom.server.item.ItemStack

/** The name of a sender in messages: the player's name, `Console` otherwise. */
val CommandSender.senderName: String
    get() = (this as? Player)?.username ?: "Console"

/** The sender as the player a "self" form of a command acts on, failing for any other sender. */
fun CommandSender.requirePlayer(): Player =
    this as? Player ?: failTranslated("essentials.common.players-only")

/** Fails the command with [key] rendered in the language of this sender. */
fun CommandSender.failTranslated(key: String, vararg placeholders: Pair<String, Any?>): Nothing =
    failCommand(translate(key, *placeholders))

/** How several targets are named in a message ("3 Spieler", "3 Spielern", "3 Entitäten"). */
enum class TargetNoun(val key: String) {
    PLAYERS("essentials.common.targets.players"),
    PLAYERS_DATIVE("essentials.common.targets.players-dative"),
    ENTITIES("essentials.common.targets.entities"),
}

/**
 * The name of the only target in the variable colour, or the number of targets with [noun]
 * ("3 Spieler") in [language].
 */
fun targetsComponent(language: String, targets: Collection<Entity>, noun: TargetNoun = TargetNoun.PLAYERS): Component =
    if (targets.size == 1) {
        targets.first().displayName().colorIfAbsent(Colors.VARIABLE_VALUE)
    } else {
        SurfTranslations.translate(language, noun.key, "count" to targets.size)
    }

/**
 * The placeholders `targets` ([targetsComponent]) and `count` (the number of targets, for plurals
 * such as `{count, plural, one {wurde} other {wurden}}`) of [targets] for a text in [language].
 */
fun targetPlaceholders(language: String, targets: Collection<Entity>, noun: TargetNoun = TargetNoun.PLAYERS) =
    arrayOf<Pair<String, Any?>>("targets" to targetsComponent(language, targets, noun), "count" to targets.size)

/** The name of an entity: the player name, its custom name or its translated type. */
fun Entity.displayName(): Component = when (this) {
    is Player -> Component.text(username)
    else -> customName ?: Component.translatable(entityType.translationKey())
}

/** The name of an instance in messages: its dimension name. */
val Instance.displayName: String
    get() = dimensionName

/**
 * Sends [message] (rendered per receiver in its language) to the console and every online player
 * holding [permission].
 */
fun broadcast(permission: String? = null, message: (language: String) -> Component) {
    val console = MinecraftServer.getCommandManager().consoleSender
    console.sendMessage(message(console.language()))
    for (player in MinecraftServer.getConnectionManager().onlinePlayers) {
        if (permission == null || player.hasPermission(permission)) player.sendMessage(message(player.language()))
    }
}

/** Sends [key] (per receiver in its language) to the console and every online player holding [permission]. */
fun broadcastTranslated(key: String, vararg placeholders: Pair<String, Any?>, permission: String? = null) =
    broadcast(permission) { language -> SurfTranslations.translate(language, key, *placeholders) }

/**
 * Fails the command with [key] (placeholders `max` and `count`) when [targets] exceeds [max] and
 * [sender] lacks [bypass].
 */
fun checkTargetCap(sender: CommandSender, targets: Collection<*>, max: Int, bypass: String, key: String) {
    if (targets.size > max && !sender.hasPermission(bypass)) {
        sender.failTranslated(key, "max" to max, "count" to targets.size)
    }
}

/** The item in the main hand, failing with the old essentials message when the hand is empty. */
fun Player.requireItemInHand(): ItemStack =
    itemInMainHand.takeUnless { it.isAir } ?: failTranslated("essentials.common.no-item-in-hand")

/** Whether the inventory of [player] holds no item at all. */
fun Player.hasEmptyInventory(): Boolean = inventory.itemStacks.all { it.isAir }

/** The entity as [LivingEntity]; fails with a message in the language of [sender] otherwise. */
fun Entity.requireLiving(sender: CommandSender): LivingEntity =
    this as? LivingEntity ?: sender.failTranslated("essentials.common.not-living")
