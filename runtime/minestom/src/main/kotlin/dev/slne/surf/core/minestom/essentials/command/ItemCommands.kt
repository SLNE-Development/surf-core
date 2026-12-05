package dev.slne.surf.core.minestom.essentials.command

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.minimessage.miniMessage
import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.argument.EnchantmentArgument
import dev.slne.surf.api.minestom.command.argument.GreedyStringArgument
import dev.slne.surf.api.minestom.command.argument.IntegerArgument
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.entitiesArgument
import dev.slne.surf.api.minestom.command.dsl.enchantmentArgument
import dev.slne.surf.api.minestom.command.dsl.integerArgument
import dev.slne.surf.api.minestom.command.dsl.playersArgument
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.essentials.util.TargetNoun
import dev.slne.surf.core.core.client.essentials.logic.downgradedItemKey
import dev.slne.surf.core.minestom.essentials.util.failTranslated
import dev.slne.surf.core.minestom.essentials.util.requireItemInHand
import dev.slne.surf.core.minestom.essentials.util.requirePlayer
import dev.slne.surf.core.core.client.essentials.logic.splitIntoStacks
import dev.slne.surf.core.minestom.essentials.util.targetPlaceholders
import dev.slne.surf.core.core.client.essentials.logic.upgradedItemKey
import java.time.Duration
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.minestom.server.command.CommandSender
import net.minestom.server.component.DataComponents
import net.minestom.server.entity.Entity
import net.minestom.server.entity.ItemEntity
import net.minestom.server.entity.LivingEntity
import net.minestom.server.entity.Player
import net.minestom.server.inventory.TransactionOption
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material
import net.minestom.server.item.component.EnchantmentList
import net.minestom.server.item.enchant.Enchantment
import net.minestom.server.registry.RegistryKey
import net.minestom.server.tag.Tag

/** The largest count of `/give`. */
private const val MAX_GIVE_COUNT = 6400

/** `/give <targets> <item> [<count>]`: count 1..6400, what does not fit is dropped at the player. */
fun giveCommand() = commandTree("give") {
    withPermission(CorePermissions.Essentials.GIVE_COMMAND)
    playersArgument("targets") {
        then(MaterialArgument("item").apply {
            anyExecutor { sender, args -> give(sender, args.get("targets"), args.get("item"), null) }
            integerArgument("count", min = 1, max = MAX_GIVE_COUNT) {
                anyExecutor { sender, args -> give(sender, args.get("targets"), args.get("item"), args.get<Int>("count")) }
            }
        })
    }
}

private fun give(sender: CommandSender, players: List<Player>, material: Material, count: Int?) {
    val amount = count ?: 1
    val prototype = ItemStack.of(material)

    for (player in players) {
        for (stackSize in splitIntoStacks(amount, prototype.maxStackSize())) {
            val leftover = player.inventory.addItemStack(prototype.withAmount(stackSize), TransactionOption.ALL)
            if (!leftover.isAir) dropAt(player, leftover)
        }
    }

    val itemName = Component.translatable(material.translationKey(), Colors.VARIABLE_VALUE)
    players.forEach { player ->
        player.sendTranslated("essentials.give.received", "amount" to amount, "item" to itemName)
    }
    sender.sendTranslated(
        "essentials.give.given",
        *targetPlaceholders(sender.language(), players),
        "amount" to amount,
        "item" to itemName,
    )
}

private fun dropAt(player: Player, item: ItemStack) {
    val instance = player.instance ?: return
    ItemEntity(item).apply {
        setPickupDelay(Duration.ZERO)
        setInstance(instance, player.position)
    }
}

/** `/enchantment` (`/enchant`): vanilla tree, entities, level ≥ 0, unsafe enchanting kept. */
fun enchantmentCommand() = commandTree("enchantment") {
    withAliases("enchant")
    withPermission(CorePermissions.Essentials.ENCHANTMENT_COMMAND)
    entitiesArgument("targets") {
        enchantmentArgument("enchantment") {
            anyExecutor { sender, args -> enchant(sender, args.get("targets"), args.get("enchantment"), null) }
            integerArgument("level", min = 0) {
                anyExecutor { sender, args -> enchant(sender, args.get("targets"), args.get("enchantment"), args.get<Int>("level")) }
            }
        }
    }
}

private fun enchantmentDescription(enchantment: RegistryKey<Enchantment>): Component =
    Component.translatable("enchantment.${enchantment.key().namespace()}.${enchantment.key().value()}")

private fun enchantmentName(enchantment: RegistryKey<Enchantment>, level: Int): Component =
    enchantmentDescription(enchantment)
        .append(Component.space())
        .append(Component.translatable("enchantment.level.$level"))

private fun ItemStack.withEnchantment(enchantment: RegistryKey<Enchantment>, level: Int): ItemStack {
    val list = get(DataComponents.ENCHANTMENTS) ?: EnchantmentList.EMPTY
    return with(DataComponents.ENCHANTMENTS, if (level == 0) list.remove(enchantment) else list.with(enchantment, level))
}

private fun enchant(sender: CommandSender, targets: List<Entity>, enchantment: RegistryKey<Enchantment>, level: Int?) {
    val enchantmentLevel = level ?: 1
    val successful = targets.filterIsInstance<LivingEntity>().filter { entity ->
        val item = entity.itemInMainHand
        if (item.isAir) return@filter false
        entity.itemInMainHand = item.withEnchantment(enchantment, enchantmentLevel)
        true
    }

    if (successful.isEmpty()) sender.failTranslated("essentials.enchantment.failed")

    val targetPlaceholders = targetPlaceholders(sender.language(), successful, TargetNoun.ENTITIES)
    when {
        enchantmentLevel == 0 -> sender.sendTranslated(
            "essentials.enchantment.removed",
            *targetPlaceholders,
            "enchantment" to enchantmentDescription(enchantment).colorIfAbsent(Colors.VARIABLE_VALUE),
        )

        level != null -> sender.sendTranslated(
            "essentials.enchantment.added-level",
            *targetPlaceholders,
            "enchantment" to enchantmentName(enchantment, enchantmentLevel).colorIfAbsent(Colors.VARIABLE_VALUE),
            "level" to enchantmentLevel,
        )

        else -> sender.sendTranslated(
            "essentials.enchantment.added",
            *targetPlaceholders,
            "enchantment" to enchantmentName(enchantment, enchantmentLevel).colorIfAbsent(Colors.VARIABLE_VALUE),
        )
    }
}

// ---------------------------------------------------------------- repair / fillstack

private fun ItemStack.isDamaged() = (get(DataComponents.DAMAGE) ?: 0) > 0

internal fun CommandAPICommand.configureRepair() {
    optionalPlayerArgument(CorePermissions.Essentials.REPAIR_COMMAND_OTHERS)
    anyExecutor { sender, args ->
        val player = targetOrSelf(sender, args)
        val self = player == sender
        val item = player.itemInMainHand

        if (item.isAir) {
            sender.failTranslated(if (self) "essentials.common.no-item-in-hand" else "essentials.repair.empty-hand-other")
        }
        if (!item.isDamaged()) {
            sender.failTranslated(if (self) "essentials.repair.not-damaged-self" else "essentials.repair.not-damaged-other")
        }

        player.itemInMainHand = item.with(DataComponents.DAMAGE, 0)

        if (self) {
            sender.sendTranslated("essentials.repair.self")
        } else {
            sender.sendTranslated("essentials.repair.summary", *targetPlaceholders(sender.language(), listOf(player)))
            player.sendTranslated("essentials.repair.target")
        }
    }
}

internal fun CommandAPICommand.configureFillstack() {
    anyExecutor { sender, _ ->
        val player = sender.requirePlayer()
        val item = player.requireItemInHand()
        player.itemInMainHand = item.withAmount(item.maxStackSize())

        player.sendTranslated("essentials.fillstack.filled")
    }
}

// ---------------------------------------------------------------- itemedit

internal fun CommandAPICommand.configureItemEdit() {
    withSubcommand(subcommand("displayname") {
        withPermission(CorePermissions.Essentials.ITEM_EDIT_COMMAND_NAME)
        withArguments(GreedyStringArgument("name"))
        anyExecutor { sender, args ->
            val player = sender.requirePlayer()
            val item = player.requireItemInHand()
            val displayName = miniMessage.deserialize(args.get<String>("name"))

            player.itemInMainHand = item.withCustomName(
                displayName.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)
            )

            player.sendTranslated("essentials.itemedit.displayname", "name" to displayName)
        }
    })

    withSubcommand(subcommand("lore") {
        withPermission(CorePermissions.Essentials.ITEM_EDIT_COMMAND_LORE)
        withArguments(IntegerArgument("line", min = 0), GreedyStringArgument("content"))
        anyExecutor { sender, args ->
            val player = sender.requirePlayer()
            val item = player.requireItemInHand()
            val line: Int = args.get("line")
            val content = miniMessage.deserialize(args.get<String>("content"))

            val lore = item.get(DataComponents.LORE).orEmpty().toMutableList()
            lore.add(line.coerceIn(0, lore.size), content)
            player.itemInMainHand = item.withLore(lore)

            player.sendTranslated("essentials.itemedit.lore", "line" to line, "text" to content)
        }
    })

    withSubcommand(subcommand("enchant") {
        withPermission(CorePermissions.Essentials.ITEM_EDIT_COMMAND_ENCHANT)
        withArguments(EnchantmentArgument("enchantment"), IntegerArgument("level", min = 1, max = 255))
        anyExecutor { sender, args ->
            val player = sender.requirePlayer()
            val item = player.requireItemInHand()
            val enchantment: RegistryKey<Enchantment> = args.get("enchantment")
            val level: Int = args.get("level")

            player.itemInMainHand = item.withEnchantment(enchantment, level)

            player.sendTranslated(
                "essentials.itemedit.enchant",
                "enchantment" to enchantment.key().value(),
                "level" to level,
            )
        }
    })
}

// ---------------------------------------------------------------- tool

internal fun CommandAPICommand.configureTool() {
    // The same action as `/surfcore essentials repair`, so it needs that node as well (as on Paper).
    withSubcommand(subcommand("repair") {
        withPermission(CorePermissions.Essentials.REPAIR_COMMAND)
        configureRepair()
    })

    withSubcommand(subcommand("upgrade") {
        withPermission(CorePermissions.Essentials.TOOL_COMMAND_UPGRADE)
        anyExecutor { sender, _ ->
            val player = sender.requirePlayer()
            val item = player.requireItemInHand()
            val upgraded = upgradedItemKey(item.material().key().asString())?.let { Material.fromKey(it) }
                ?: player.failTranslated("essentials.tool.cannot-upgrade")

            player.itemInMainHand = item.withMaterial(upgraded)
            player.sendTranslated("essentials.tool.upgraded")
        }
    })

    withSubcommand(subcommand("downgrade") {
        withPermission(CorePermissions.Essentials.TOOL_COMMAND_DOWNGRADE)
        anyExecutor { sender, _ ->
            val player = sender.requirePlayer()
            val item = player.requireItemInHand()
            val downgraded = downgradedItemKey(item.material().key().asString())?.let { Material.fromKey(it) }
                ?: player.failTranslated("essentials.tool.cannot-downgrade")

            player.itemInMainHand = item.withMaterial(downgraded)
            player.sendTranslated("essentials.tool.downgraded")
        }
    })
}

// ---------------------------------------------------------------- knight / makespecial

/** A knight item named by [nameKey] in the language of [player]. */
private fun knightItem(player: Player, material: Material, nameKey: String, vararg enchantments: RegistryKey<Enchantment>): ItemStack {
    var list = EnchantmentList.EMPTY
    for (enchantment in enchantments) list = list.with(enchantment, 10)
    return ItemStack.of(material)
        .with(DataComponents.ENCHANTMENTS, list)
        .with(DataComponents.UNBREAKABLE)
        .withCustomName(player.translate(nameKey).decoration(TextDecoration.ITALIC, false))
}

internal fun CommandAPICommand.configureKnight() {
    anyExecutor { sender, _ ->
        val player = sender.requirePlayer()
        player.helmet = knightItem(
            player, Material.GOLDEN_HELMET, "essentials.knight.helmet",
            Enchantment.AQUA_AFFINITY, Enchantment.RESPIRATION, Enchantment.PROTECTION,
        )
        player.chestplate = knightItem(player, Material.GOLDEN_CHESTPLATE, "essentials.knight.chestplate", Enchantment.PROTECTION)
        player.leggings = knightItem(
            player, Material.GOLDEN_LEGGINGS, "essentials.knight.leggings", Enchantment.SWIFT_SNEAK, Enchantment.PROTECTION,
        )
        player.boots = knightItem(
            player, Material.GOLDEN_BOOTS, "essentials.knight.boots", Enchantment.DEPTH_STRIDER, Enchantment.PROTECTION,
        )
        player.inventory.setItemStack(
            0,
            knightItem(
                player, Material.GOLDEN_SWORD, "essentials.knight.sword",
                Enchantment.FIRE_ASPECT, Enchantment.SHARPNESS, Enchantment.LOOTING,
            )
        )

        player.sendTranslated("essentials.knight.equipped")
    }
}

/** Marks a special item like the Paper `SpecialItemService` (the pickup announcement is Paper only). */
val SPECIAL_ITEM = Tag.Boolean("surf_core_special")
private val SPECIAL_ITEM_ANNOUNCED = Tag.Boolean("surf_core_special_announced")

internal fun CommandAPICommand.configureMakeSpecial() {
    anyExecutor { sender, _ ->
        val player = sender.requirePlayer()
        val item = player.requireItemInHand()
        player.itemInMainHand = item.withTag(SPECIAL_ITEM, true).withTag(SPECIAL_ITEM_ANNOUNCED, null)

        player.sendTranslated("essentials.makespecial.marked")
    }
}
