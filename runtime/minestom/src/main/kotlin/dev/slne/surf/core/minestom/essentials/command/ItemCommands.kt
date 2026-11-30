package dev.slne.surf.core.minestom.essentials.command

import dev.slne.surf.api.core.messages.adventure.sendText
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
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.failCommand
import dev.slne.surf.core.minestom.essentials.util.downgradedItemKey
import dev.slne.surf.core.minestom.essentials.util.requireItemInHand
import dev.slne.surf.core.minestom.essentials.util.requirePlayer
import dev.slne.surf.core.minestom.essentials.util.splitIntoStacks
import dev.slne.surf.core.minestom.essentials.util.upgradedItemKey
import dev.slne.surf.core.minestom.essentials.util.variableTranslatable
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

    sender.sendText {
        appendSuccessPrefix()
        success("Du hast ")
        if (count != null) {
            variableValue(amount.toString())
            success("x ")
        }
        variableTranslatable(material.translationKey())
        success(" an ")
        variableValue(players.size.toString())
        success(" Spieler vergeben.")
    }
    players.forEach { player ->
        player.sendText {
            appendSuccessPrefix()
            success("Du hast ")
            if (count != null) {
                variableValue(amount.toString())
                success("x ")
            }
            variableTranslatable(material.translationKey())
            success(" erhalten.")
        }
    }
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

private fun enchantmentName(enchantment: RegistryKey<Enchantment>, level: Int): Component =
    Component.translatable("enchantment.${enchantment.key().namespace()}.${enchantment.key().value()}")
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

    if (successful.isEmpty()) failCommand("Es konnte keinem Spieler die Verzauberung vergeben werden.")

    sender.sendText {
        appendSuccessPrefix()
        success("Du hast ")
        append(enchantmentName(enchantment, enchantmentLevel).colorIfAbsent(dev.slne.surf.api.core.messages.Colors.VARIABLE_VALUE))
        if (level != null) {
            success(" auf Stufe ")
            variableValue(enchantmentLevel)
        }
        success(" an ")
        variableValue(successful.size.toString())
        success(" Spieler vergeben.")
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
            failCommand(if (self) "Du musst ein Item in der Hand halten." else "Der Spieler muss ein Item in der Hand halten.")
        }
        if (!item.isDamaged()) {
            failCommand(if (self) "Das Item in deiner Hand ist nicht beschädigt." else "Das Item in der Hand des Spielers ist nicht beschädigt.")
        }

        player.itemInMainHand = item.with(DataComponents.DAMAGE, 0)

        sender.sendText {
            appendSuccessPrefix()
            success("Das Item wurde repariert.")
        }
        if (!self) {
            player.sendText {
                appendSuccessPrefix()
                success("Dein Item wurde repariert.")
            }
        }
    }
}

internal fun CommandAPICommand.configureFillstack() {
    anyExecutor { sender, _ ->
        val player = sender.requirePlayer()
        val item = player.requireItemInHand()
        player.itemInMainHand = item.withAmount(item.maxStackSize())

        player.sendText {
            appendSuccessPrefix()
            success("Der Item wurde aufgefüllt.")
        }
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

            player.sendText {
                appendSuccessPrefix()
                success("Der Name des Items wurde zu ")
                append(displayName)
                success(" geändert.")
            }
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

            player.sendText {
                appendSuccessPrefix()
                success("Die Lore-Zeile ")
                variableValue(line)
                success(" des Items wurde zu ")
                append(content)
                success(" geändert.")
            }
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

            player.sendText {
                appendSuccessPrefix()
                success("Der Verzauberung ")
                variableValue(enchantment.key().value())
                success(" mit der Stufe ")
                variableValue(level.toString())
                success(" wurde zum Item hinzugefügt.")
            }
        }
    })
}

// ---------------------------------------------------------------- tool

internal fun CommandAPICommand.configureTool() {
    withSubcommand(subcommand("repair") { configureRepair() })

    withSubcommand(subcommand("upgrade") {
        withPermission(CorePermissions.Essentials.TOOL_COMMAND_UPGRADE)
        anyExecutor { sender, _ ->
            val player = sender.requirePlayer()
            val item = player.requireItemInHand()
            val upgraded = upgradedItemKey(item.material().key().asString())?.let { Material.fromKey(it) }
                ?: failCommand("Dieses Item kann nicht verbessert werden.")

            player.itemInMainHand = item.withMaterial(upgraded)
            player.sendText {
                appendSuccessPrefix()
                success("Das Item wurde verbessert.")
            }
        }
    })

    withSubcommand(subcommand("downgrade") {
        withPermission(CorePermissions.Essentials.TOOL_COMMAND_DOWNGRADE)
        anyExecutor { sender, _ ->
            val player = sender.requirePlayer()
            val item = player.requireItemInHand()
            val downgraded = downgradedItemKey(item.material().key().asString())?.let { Material.fromKey(it) }
                ?: failCommand("Dieses Item kann nicht verschlechtert werden.")

            player.itemInMainHand = item.withMaterial(downgraded)
            player.sendText {
                appendSuccessPrefix()
                success("Das Item wurde verschlechtert.")
            }
        }
    })
}

// ---------------------------------------------------------------- knight / makespecial

private fun knightItem(material: Material, name: String, vararg enchantments: RegistryKey<Enchantment>): ItemStack {
    var list = EnchantmentList.EMPTY
    for (enchantment in enchantments) list = list.with(enchantment, 10)
    return ItemStack.of(material)
        .with(DataComponents.ENCHANTMENTS, list)
        .with(DataComponents.UNBREAKABLE)
        .withCustomName(dev.slne.surf.api.core.messages.adventure.buildText { variableValue(name) }
            .decoration(TextDecoration.ITALIC, false))
}

internal fun CommandAPICommand.configureKnight() {
    anyExecutor { sender, _ ->
        val player = sender.requirePlayer()
        player.helmet = knightItem(Material.GOLDEN_HELMET, "Ritterhelm", Enchantment.AQUA_AFFINITY, Enchantment.RESPIRATION, Enchantment.PROTECTION)
        player.chestplate = knightItem(Material.GOLDEN_CHESTPLATE, "Ritterbrustplatte", Enchantment.PROTECTION)
        player.leggings = knightItem(Material.GOLDEN_LEGGINGS, "Ritterhose", Enchantment.SWIFT_SNEAK, Enchantment.PROTECTION)
        player.boots = knightItem(Material.GOLDEN_BOOTS, "Ritterschuhe", Enchantment.DEPTH_STRIDER, Enchantment.PROTECTION)
        player.inventory.setItemStack(
            0,
            knightItem(Material.GOLDEN_SWORD, "Ritters' Klinge", Enchantment.FIRE_ASPECT, Enchantment.SHARPNESS, Enchantment.LOOTING)
        )

        player.sendText {
            appendSuccessPrefix()
            success("Du bist nun ein edler Ritter!")
        }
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

        player.sendText {
            appendSuccessPrefix()
            success("Das Item wurde als Spezialitem markiert.")
        }
    }
}
