package dev.slne.surf.core.minestom.essentials.util

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.core.minestom.command.failCommand
import net.kyori.adventure.text.Component
import net.minestom.server.MinecraftServer
import net.minestom.server.command.CommandSender
import net.minestom.server.entity.Entity
import net.minestom.server.entity.GameMode
import net.minestom.server.entity.LivingEntity
import net.minestom.server.entity.Player
import net.minestom.server.instance.Instance
import net.minestom.server.item.ItemStack

/** The name of a sender in messages: the player's name, `Console` otherwise. */
val CommandSender.senderName: String
    get() = (this as? Player)?.username ?: "Console"

/** The sender as the player a "self" form of a command acts on, failing for any other sender. */
fun CommandSender.requirePlayer(): Player =
    this as? Player ?: failCommand("Dieser Befehl kann nur von einem Spieler ausgeführt werden.")

/** The name of an entity: the player name, its custom name or its translated type. */
fun Entity.displayName(): Component = when (this) {
    is Player -> Component.text(username)
    else -> customName ?: Component.translatable(entityType.translationKey())
}

/** Appends the [entity]'s name in the variable value color. */
fun SurfComponentBuilder.variableEntity(entity: Entity): SurfComponentBuilder =
    append(entity.displayName().colorIfAbsent(Colors.VARIABLE_VALUE))

/** Appends `name` for one entity or `<n> <plural>` for several, as the old essentials did. */
fun SurfComponentBuilder.variableTargets(targets: Collection<Entity>, plural: String): SurfComponentBuilder =
    if (targets.size == 1) variableEntity(targets.first()) else variableValue("${targets.size} $plural")

/** Appends the translated name of [gameMode] in the variable value color. */
fun SurfComponentBuilder.variableGameMode(gameMode: GameMode): SurfComponentBuilder =
    append(Component.translatable("gameMode.${gameMode.name.lowercase()}", Colors.VARIABLE_VALUE))

/** Appends a translated name in the variable value color. */
fun SurfComponentBuilder.variableTranslatable(key: String): SurfComponentBuilder =
    append(Component.translatable(key, Colors.VARIABLE_VALUE))

/** The name of an instance in messages: its dimension name. */
val Instance.displayName: String
    get() = dimensionName

/** Sends [message] to the console and every online player holding [permission]. */
fun broadcast(message: Component, permission: String? = null) {
    MinecraftServer.getCommandManager().consoleSender.sendMessage(message)
    for (player in MinecraftServer.getConnectionManager().onlinePlayers) {
        if (permission == null || player.hasPermission(permission)) player.sendMessage(message)
    }
}

/** Fails the command when [targets] exceeds [max] and [sender] lacks [bypass]. */
fun checkTargetCap(sender: CommandSender, targets: Collection<*>, max: Int, bypass: String, what: String) {
    if (targets.size > max && !sender.hasPermission(bypass)) {
        failCommand("Du kannst maximal $max Entitäten auf einmal $what. (${targets.size})")
    }
}

/** The item in the main hand, failing with the old essentials message when the hand is empty. */
fun Player.requireItemInHand(): ItemStack =
    itemInMainHand.takeUnless { it.isAir } ?: failCommand("Du musst ein Item in der Hand halten.")

/** Whether the inventory of [player] holds no item at all. */
fun Player.hasEmptyInventory(): Boolean = inventory.itemStacks.all { it.isAir }

/** The entity as [LivingEntity] or a German error. */
fun Entity.requireLiving(): LivingEntity =
    this as? LivingEntity ?: failCommand("Dieses Entity ist kein Lebewesen.")
