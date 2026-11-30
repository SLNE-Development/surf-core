package dev.slne.surf.core.minestom.essentials.command

import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.argument.EntitiesArgument
import dev.slne.surf.api.minestom.command.argument.FloatArgument
import dev.slne.surf.api.minestom.command.argument.PlayersArgument
import dev.slne.surf.api.minestom.command.argument.ResourceArgument
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.booleanArgument
import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.doubleArgument
import dev.slne.surf.api.minestom.command.dsl.entitiesArgument
import dev.slne.surf.api.minestom.command.dsl.entityArgument
import dev.slne.surf.api.minestom.command.dsl.entityTypeArgument
import dev.slne.surf.api.minestom.command.dsl.floatArgument
import dev.slne.surf.api.minestom.command.dsl.integerArgument
import dev.slne.surf.api.minestom.command.dsl.literalArgument
import dev.slne.surf.api.minestom.command.dsl.locationArgument
import dev.slne.surf.api.minestom.command.dsl.multiLiteralArgument
import dev.slne.surf.api.minestom.command.dsl.potionEffectArgument
import dev.slne.surf.api.minestom.command.dsl.resourceLocationArgument
import dev.slne.surf.api.minestom.command.executor.CommandArguments
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.failCommand
import dev.slne.surf.core.minestom.essentials.util.checkTargetCap
import dev.slne.surf.core.minestom.essentials.util.requireLiving
import dev.slne.surf.core.minestom.essentials.util.requirePlayer
import dev.slne.surf.core.minestom.essentials.util.senderName
import dev.slne.surf.core.minestom.essentials.util.userContent
import dev.slne.surf.core.minestom.essentials.util.variableEntity
import dev.slne.surf.core.minestom.essentials.util.variableTargets
import dev.slne.surf.core.minestom.essentials.util.variableTranslatable
import java.time.Duration
import net.kyori.adventure.key.Key
import net.minestom.server.MinecraftServer
import net.minestom.server.command.CommandSender
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.Entity
import net.minestom.server.entity.EntityType
import net.minestom.server.entity.LivingEntity
import net.minestom.server.entity.Player
import net.minestom.server.entity.attribute.Attribute
import net.minestom.server.entity.attribute.AttributeModifier
import net.minestom.server.entity.attribute.AttributeOperation
import net.minestom.server.entity.damage.Damage
import net.minestom.server.entity.damage.DamageType
import net.minestom.server.instance.Instance
import net.minestom.server.potion.Potion
import net.minestom.server.potion.PotionEffect
import net.minestom.server.registry.RegistryKey

private const val MAX_KILL_ENTITIES = 100
private const val MAX_SUMMON_AMOUNT = 100

// ---------------------------------------------------------------- kill

/** Kills [entity] like vanilla's `generic_kill`: living entities die, everything else is removed. */
private fun killEntity(entity: Entity) {
    if (entity is LivingEntity) entity.kill() else entity.remove()
}

fun killCommand() = commandTree("kill") {
    withPermission(CorePermissions.Essentials.KILL_COMMAND)
    anyExecutor { sender, _ ->
        val player = sender.requirePlayer()
        player.kill()
        player.sendText {
            appendSuccessPrefix()
            success("Du wurdest getötet.")
        }
    }

    entitiesArgument("targets") {
        withPermission(CorePermissions.Essentials.KILL_COMMAND_OTHERS)
        anyExecutor { sender, args ->
            val targets: List<Entity> = args.get("targets")
            checkTargetCap(sender, targets, MAX_KILL_ENTITIES, CorePermissions.Essentials.KILL_COMMAND_MANY, "töten")

            targets.forEach { target ->
                killEntity(target)
                if (target is Player && target != sender) {
                    target.sendText {
                        appendSuccessPrefix()
                        success("Du wurdest von ")
                        variableValue(sender.senderName)
                        success(" getötet.")
                    }
                }
            }

            sender.sendText {
                appendSuccessPrefix()
                success("Du hast ")
                variableValue(targets.size.toString())
                success(" Entität(en) getötet.")
            }
        }
    }

    then(HashTagEntityTypeArgument("entityType").apply {
        withPermission(CorePermissions.Essentials.KILL_COMMAND_HASHTAG)
        anyExecutor { sender, args ->
            val entityType: EntityType = args.get("entityType")
            val instances = (sender as? Entity)?.instance?.let(::listOf)
                ?: MinecraftServer.getInstanceManager().instances.toList()
            val entities = instances.flatMap { it.entities }.filter { it.entityType == entityType }

            checkTargetCap(sender, entities, MAX_KILL_ENTITIES, CorePermissions.Essentials.KILL_COMMAND_MANY, "töten")
            if (entities.isEmpty()) {
                sender.sendText {
                    appendErrorPrefix()
                    error("Es wurden keine Entitäten vom Typ ")
                    variableTranslatable(entityType.translationKey())
                    error(" gefunden.")
                }
                return@anyExecutor
            }

            entities.forEach(::killEntity)
            sender.sendText {
                appendSuccessPrefix()
                success("Du hast ")
                variableValue(entities.size.toString())
                success(" Entität(en) vom Typ ")
                variableTranslatable(entityType.translationKey())
                success(" getötet.")
            }
        }
    })
}

// ---------------------------------------------------------------- effect

private const val DEFAULT_EFFECT_SECONDS = 30

/** `/effect` after the vanilla tree: seconds or `infinite`, amplifier 0..255, particles shown by default. */
fun effectCommand() = commandTree("effect") {
    withPermission(CorePermissions.Essentials.EFFECT_COMMAND)

    literalArgument("list") {
        anyExecutor { sender, _ ->
            val player = sender.requirePlayer()
            val effects = player.activeEffects
            if (effects.isEmpty()) failCommand("Du hast keine aktiven Effekte.")

            player.sendText {
                appendInfoPrefix()
                info("Du hast aktuell ")
                variableValue(effects.size)
                info(" aktive Effekte: ")
                effects.forEachIndexed { index, effect ->
                    if (index > 0) spacer(", ")
                    variableTranslatable(effect.potion().effect().translationKey())
                }
            }
        }
    }

    literalArgument("give") {
        entitiesArgument("targets") {
            potionEffectArgument("effect") {
                anyExecutor { sender, args -> giveEffect(sender, args, DEFAULT_EFFECT_SECONDS) }

                literalArgument("infinite") {
                    anyExecutor { sender, args -> giveEffect(sender, args, null) }
                    integerArgument("amplifier", min = 0, max = 255) {
                        anyExecutor { sender, args -> giveEffect(sender, args, null) }
                        booleanArgument("hideParticles") {
                            anyExecutor { sender, args -> giveEffect(sender, args, null) }
                        }
                    }
                }

                integerArgument("seconds", min = 1, max = 1_000_000) {
                    anyExecutor { sender, args -> giveEffect(sender, args, args.get<Int>("seconds")) }
                    integerArgument("amplifier", min = 0, max = 255) {
                        anyExecutor { sender, args -> giveEffect(sender, args, args.get<Int>("seconds")) }
                        booleanArgument("hideParticles") {
                            anyExecutor { sender, args -> giveEffect(sender, args, args.get<Int>("seconds")) }
                        }
                    }
                }
            }
        }
    }

    literalArgument("clear") {
        anyExecutor { sender, _ ->
            val player = sender.requirePlayer()
            if (player.activeEffects.isEmpty()) failCommand("Du hast keine aktiven Effekte.")
            player.clearEffects()
            player.sendText {
                appendSuccessPrefix()
                success("Du hast alle deine Effekte entfernt.")
            }
        }

        entitiesArgument("targets") {
            anyExecutor { sender, args ->
                val targets: List<Entity> = args.get("targets")
                targets.forEach(Entity::clearEffects)
                sender.sendText {
                    appendSuccessPrefix()
                    success("Du hast alle Effekte von ")
                    variableTargets(targets, "Spielern")
                    success(" entfernt.")
                }
            }

            potionEffectArgument("effect") {
                anyExecutor { sender, args ->
                    val targets: List<Entity> = args.get("targets")
                    val effect: PotionEffect = args.get("effect")
                    targets.forEach { it.removeEffect(effect) }
                    sender.sendText {
                        appendSuccessPrefix()
                        success("Du hast den Effekt ")
                        variableTranslatable(effect.translationKey())
                        success(" von ")
                        variableTargets(targets, "Spielern")
                        success(" entfernt.")
                    }
                }
            }
        }
    }
}

/** Gives the parsed effect; [seconds] `null` is infinite. */
private fun giveEffect(sender: CommandSender, args: CommandArguments, seconds: Int?) {
    val targets: List<Entity> = args.get("targets")
    val effect: PotionEffect = args.get("effect")
    val amplifier = args.getOptional<Int>("amplifier") ?: 0
    val hideParticles = args.getOptional<Boolean>("hideParticles") ?: false
    val duration = seconds?.let { it * 20 } ?: Potion.INFINITE_DURATION

    var flags = Potion.ICON_FLAG.toInt()
    if (!hideParticles) flags = flags or Potion.PARTICLES_FLAG.toInt()
    targets.forEach { it.addEffect(Potion(effect, amplifier, duration, flags)) }

    sender.sendText {
        appendSuccessPrefix()
        success("Du hast ")
        variableTranslatable(effect.translationKey())
        success(" für ")
        variableValue(seconds?.let { Duration.ofSeconds(it.toLong()).userContent() } ?: "Unbegrenzt")
        success(" an ")
        variableTargets(targets, "Spielern")
        success(" vergeben.")
    }
}

// ---------------------------------------------------------------- summon

/** `/summon <entity> [<pos>] [<amount>]`: no NBT (Minestom), entities without AI; source rotation kept. */
fun summonCommand() = commandTree("summon") {
    withPermission(CorePermissions.Essentials.SUMMON_COMMAND)
    entityTypeArgument("entity") {
        anyExecutor { sender, args ->
            val player = sender.requirePlayer()
            summon(sender, args.get("entity"), player.instance ?: return@anyExecutor, player.position, 1)
        }

        locationArgument("pos") {
            anyExecutor { sender, args -> summonAt(sender, args, 1) }
            integerArgument("amount", min = 1, max = MAX_SUMMON_AMOUNT) {
                anyExecutor { sender, args -> summonAt(sender, args, args.get<Int>("amount")) }
            }
        }
    }
}

private fun summonAt(sender: CommandSender, args: CommandArguments, amount: Int) {
    val source = sender as? Entity
    val instance = source?.instance ?: MinecraftServer.getInstanceManager().instances.firstOrNull()
        ?: failCommand("Es gibt keine Welt, in der beschworen werden kann.")
    val pos: Vec = args.get("pos")
    summon(sender, args.get("entity"), instance, Pos(pos, source?.position?.yaw() ?: 0f, source?.position?.pitch() ?: 0f), amount)
}

private fun summon(sender: CommandSender, type: EntityType, instance: Instance, position: Pos, amount: Int) {
    if (type == EntityType.PLAYER) failCommand("Dieses Entity kann nicht beschworen werden.")

    repeat(amount) {
        val entity = if (type == EntityType.ITEM || type == EntityType.LIGHTNING_BOLT) Entity(type) else LivingEntity(type)
        entity.setInstance(instance, position)
    }

    sender.sendText {
        appendSuccessPrefix()
        success("Du hast ")
        if (amount > 1) success("$amount ")
        variableTranslatable(type.translationKey())
        success(" beschworen.")
    }
}

// ---------------------------------------------------------------- ride

/** `/ride <target> mount <vehicle>|dismount` after the vanilla tree, plus `/ride <target>` for oneself. */
fun rideCommand() = commandTree("ride") {
    withPermission(CorePermissions.Essentials.RIDE_COMMAND)
    entityArgument("target") {
        anyExecutor { sender, args ->
            val player = sender.requirePlayer()
            val target: Entity = args.get("target")
            mount(player, target)
            player.sendText {
                appendSuccessPrefix()
                success("Du sitzt nun auf ")
                variableEntity(target)
                success(".")
            }
        }

        literalArgument("mount") {
            entityArgument("vehicle") {
                anyExecutor { sender, args ->
                    val target: Entity = args.get("target")
                    val vehicle: Entity = args.get("vehicle")
                    mount(target, vehicle)
                    sender.sendText {
                        appendSuccessPrefix()
                        success("Du hast ")
                        variableEntity(target)
                        success(" auf ")
                        variableEntity(vehicle)
                        success(" gesetzt.")
                    }
                }
            }
        }

        literalArgument("dismount") {
            anyExecutor { sender, args ->
                val target: Entity = args.get("target")
                val vehicle = target.vehicle ?: failCommand("Dieses Entity reitet auf nichts.")
                vehicle.removePassenger(target)
                sender.sendText {
                    appendSuccessPrefix()
                    variableEntity(target)
                    success(" wurde abgesetzt.")
                }
            }
        }
    }
}

/** Vanilla's checks of `/ride … mount`: no self, no players as vehicle, no loops, same instance. */
private fun mount(target: Entity, vehicle: Entity) {
    if (target == vehicle) failCommand("Du kannst ein Entity nicht auf sich selbst setzen.")
    if (vehicle is Player) failCommand("Auf Spielern kann nicht geritten werden.")
    if (target.vehicle != null) failCommand("Dieses Entity reitet bereits.")
    if (target.instance != vehicle.instance) failCommand("Die Entities befinden sich in verschiedenen Welten.")

    var current: Entity? = vehicle
    while (current != null) {
        if (current == target) failCommand("Ein Entity kann nicht auf seinem eigenen Passagier reiten.")
        current = current.vehicle
    }

    vehicle.addPassenger(target)
}

// ---------------------------------------------------------------- attribute

/** `/attribute` after the vanilla 26.3 tree on Minestom's attributes. */
fun attributeCommand() = commandTree("attribute") {
    withPermission(CorePermissions.Essentials.ATTRIBUTE_COMMAND)
    entityArgument("target") {
        then(AttributeArgument("attribute").apply {
            literalArgument("get") {
                anyExecutor { sender, args -> attributeGet(sender, args, base = false) }
                doubleArgument("scale") { anyExecutor { sender, args -> attributeGet(sender, args, base = false) } }
            }

            literalArgument("base") {
                literalArgument("get") {
                    anyExecutor { sender, args -> attributeGet(sender, args, base = true) }
                    doubleArgument("scale") { anyExecutor { sender, args -> attributeGet(sender, args, base = true) } }
                }
                literalArgument("set") {
                    doubleArgument("value") {
                        anyExecutor { sender, args ->
                            val (entity, attribute) = attributeOf(args)
                            val value: Double = args.get("value")
                            entity.getAttribute(attribute).baseValue = value
                            sendAttributeChanged(sender, entity, attribute, "Der Basiswert", value)
                        }
                    }
                }
                literalArgument("reset") {
                    anyExecutor { sender, args ->
                        val (entity, attribute) = attributeOf(args)
                        entity.getAttribute(attribute).baseValue = attribute.defaultValue()
                        sendAttributeChanged(sender, entity, attribute, "Der Basiswert", attribute.defaultValue())
                    }
                }
            }

            literalArgument("modifier") {
                literalArgument("add") {
                    resourceLocationArgument("id") {
                        doubleArgument("value") {
                            multiLiteralArgument("operation", "add_value", "add_multiplied_base", "add_multiplied_total") {
                                anyExecutor { sender, args ->
                                    val (entity, attribute) = attributeOf(args)
                                    val id: Key = args.get("id")
                                    val instance = entity.getAttribute(attribute)
                                    if (instance.modifiers().any { it.id() == id }) {
                                        failCommand("Der Modifikator $id existiert bereits.")
                                    }
                                    val operation = AttributeOperation.valueOf(args.get<String>("operation").uppercase())
                                    instance.addModifier(AttributeModifier(id, args.get<Double>("value"), operation))
                                    sender.sendText {
                                        appendSuccessPrefix()
                                        success("Der Modifikator ")
                                        variableValue(id.asString())
                                        success(" wurde zum Attribut ")
                                        variableTranslatable(attribute.translationKey())
                                        success(" von ")
                                        variableEntity(entity)
                                        success(" hinzugefügt.")
                                    }
                                }
                            }
                        }
                    }
                }

                literalArgument("remove") {
                    resourceLocationArgument("id") {
                        anyExecutor { sender, args ->
                            val (entity, attribute) = attributeOf(args)
                            val id: Key = args.get("id")
                            entity.getAttribute(attribute).removeModifier(id)
                                ?: failCommand("Der Modifikator $id existiert nicht.")
                            sender.sendText {
                                appendSuccessPrefix()
                                success("Der Modifikator ")
                                variableValue(id.asString())
                                success(" wurde vom Attribut ")
                                variableTranslatable(attribute.translationKey())
                                success(" von ")
                                variableEntity(entity)
                                success(" entfernt.")
                            }
                        }
                    }
                }

                literalArgument("value") {
                    literalArgument("get") {
                        resourceLocationArgument("id") {
                            anyExecutor { sender, args -> modifierGet(sender, args) }
                            doubleArgument("scale") { anyExecutor { sender, args -> modifierGet(sender, args) } }
                        }
                    }
                }
            }
        })
    }
}

private fun attributeOf(args: CommandArguments): Pair<LivingEntity, Attribute> {
    val entity = args.get<Entity>("target").requireLiving()
    return entity to args.get<Attribute>("attribute")
}

private fun attributeGet(sender: CommandSender, args: CommandArguments, base: Boolean) {
    val (entity, attribute) = attributeOf(args)
    val instance = entity.getAttribute(attribute)
    val scale = args.getOptional<Double>("scale") ?: 1.0
    val value = (if (base) instance.baseValue else instance.value) * scale

    sender.sendText {
        appendInfoPrefix()
        info(if (base) "Der Basiswert des Attributs " else "Der Wert des Attributs ")
        variableTranslatable(attribute.translationKey())
        info(" von ")
        variableEntity(entity)
        info(" beträgt ")
        variableValue(value)
        info(".")
    }
}

private fun modifierGet(sender: CommandSender, args: CommandArguments) {
    val (entity, attribute) = attributeOf(args)
    val id: Key = args.get("id")
    val modifier = entity.getAttribute(attribute).modifiers().firstOrNull { it.id() == id }
        ?: failCommand("Der Modifikator $id existiert nicht.")
    val scale = args.getOptional<Double>("scale") ?: 1.0

    sender.sendText {
        appendInfoPrefix()
        info("Der Modifikator ")
        variableValue(id.asString())
        info(" des Attributs ")
        variableTranslatable(attribute.translationKey())
        info(" von ")
        variableEntity(entity)
        info(" beträgt ")
        variableValue(modifier.amount() * scale)
        info(".")
    }
}

private fun sendAttributeChanged(sender: CommandSender, entity: Entity, attribute: Attribute, what: String, value: Double) {
    sender.sendText {
        appendSuccessPrefix()
        success("$what des Attributs ")
        variableTranslatable(attribute.translationKey())
        success(" von ")
        variableEntity(entity)
        success(" wurde auf ")
        variableValue(value)
        success(" gesetzt.")
    }
}

// ---------------------------------------------------------------- damage / hurt / strike

private fun sendHurt(sender: CommandSender, targets: List<Entity>, amount: Float) {
    sender.sendText {
        appendSuccessPrefix()
        success("Du hast ")
        variableTargets(targets, "Entitäten")
        success(" ")
        variableValue("${amount}x")
        success(" geschlagen.")
    }
}

/** `/damage <target> <amount> [<damageType> [at <location> | by <entity> [from <cause>]]]` (vanilla). */
fun damageCommand() = commandTree("damage") {
    withPermission(CorePermissions.Essentials.HURT_COMMAND)
    entityArgument("target") {
        floatArgument("amount", min = 0f) {
            anyExecutor { sender, args -> damage(sender, args, DamageType.GENERIC, null, null, null) }

            then(ResourceArgument("damageType", "minecraft:damage_type", MinecraftServer.getDamageTypeRegistry()).apply {
                anyExecutor { sender, args -> damage(sender, args, args.get("damageType"), null, null, null) }

                literalArgument("at") {
                    locationArgument("location") {
                        anyExecutor { sender, args -> damage(sender, args, args.get("damageType"), args.get<Vec>("location"), null, null) }
                    }
                }
                literalArgument("by") {
                    entityArgument("entity") {
                        anyExecutor { sender, args ->
                            val by: Entity = args.get("entity")
                            damage(sender, args, args.get("damageType"), null, by, by)
                        }
                        literalArgument("from") {
                            entityArgument("cause") {
                                anyExecutor { sender, args ->
                                    damage(sender, args, args.get("damageType"), null, args.get<Entity>("entity"), args.get<Entity>("cause"))
                                }
                            }
                        }
                    }
                }
            })
        }
    }
}

private fun damage(
    sender: CommandSender,
    args: CommandArguments,
    type: RegistryKey<DamageType>,
    at: Vec?,
    source: Entity?,
    attacker: Entity?,
) {
    val target = args.get<Entity>("target").requireLiving()
    val amount: Float = args.get("amount")
    if (!target.damage(Damage(type, source, attacker, at ?: source?.position, amount))) {
        failCommand("Das Ziel kann diesen Schaden nicht erleiden.")
    }
    sendHurt(sender, listOf(target), amount)
}

internal fun CommandAPICommand.configureHurt() {
    withArguments(EntitiesArgument("targets"), FloatArgument("amount", min = 0f))
    anyExecutor { sender, args ->
        val targets = args.get<List<Entity>>("targets").filterIsInstance<LivingEntity>()
        if (targets.isEmpty()) failCommand("Es wurde kein Lebewesen gefunden.")
        val amount: Float = args.get("amount")
        targets.forEach { it.damage(DamageType.GENERIC, amount) }
        sendHurt(sender, targets, amount)
    }
}

/** Lightning is visual only on Minestom: the bolt neither damages nor sets fire. */
internal fun CommandAPICommand.configureStrike() {
    withArguments(PlayersArgument("players"))
    anyExecutor { sender, args ->
        val players: List<Player> = args.get("players")
        players.forEach { player ->
            val instance = player.instance ?: return@forEach
            val bolt = Entity(EntityType.LIGHTNING_BOLT)
            bolt.setInstance(instance, player.position)
            bolt.scheduleRemove(Duration.ofSeconds(1))
        }

        sender.sendText {
            appendSuccessPrefix()
            success("Du hast ")
            variableValue(players.size.toString())
            success(" Spieler vom Blitz treffen lassen.")
        }
    }
}
