package dev.slne.surf.core.minestom.essentials.command

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.joinToComponent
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
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.essentials.util.TargetNoun
import dev.slne.surf.core.minestom.essentials.util.checkTargetCap
import dev.slne.surf.core.minestom.essentials.util.displayName
import dev.slne.surf.core.minestom.essentials.util.failTranslated
import dev.slne.surf.core.minestom.essentials.util.requireLiving
import dev.slne.surf.core.minestom.essentials.util.requirePlayer
import dev.slne.surf.core.minestom.essentials.util.senderName
import dev.slne.surf.core.minestom.essentials.util.targetPlaceholders
import java.time.Duration
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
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

/** The name of an entity in the variable value colour, for `<var>{…}</var>` placeholders. */
private fun Entity.nameComponent(): Component = displayName().colorIfAbsent(Colors.VARIABLE_VALUE)

/** A translated name ([translationKey]) in the variable value colour. */
private fun variableTranslatable(translationKey: String): Component =
    Component.translatable(translationKey, Colors.VARIABLE_VALUE)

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
        player.sendTranslated("essentials.kill.self")
    }

    entitiesArgument("targets") {
        withPermission(CorePermissions.Essentials.KILL_COMMAND_OTHERS)
        anyExecutor { sender, args ->
            val targets: List<Entity> = args.get("targets")
            checkTargetCap(sender, targets, MAX_KILL_ENTITIES, CorePermissions.Essentials.KILL_COMMAND_MANY, "essentials.kill.too-many")

            targets.forEach { target ->
                killEntity(target)
                if (target is Player && target != sender) {
                    target.sendTranslated("essentials.kill.killed-by", "player" to sender.senderName)
                }
            }

            sender.sendTranslated("essentials.kill.killed", "count" to targets.size)
        }
    }

    then(HashTagEntityTypeArgument("entityType").apply {
        withPermission(CorePermissions.Essentials.KILL_COMMAND_HASHTAG)
        anyExecutor { sender, args ->
            val entityType: EntityType = args.get("entityType")
            val instances = (sender as? Entity)?.instance?.let(::listOf)
                ?: MinecraftServer.getInstanceManager().instances.toList()
            val entities = instances.flatMap { it.entities }.filter { it.entityType == entityType }
            val typeName = variableTranslatable(entityType.translationKey())

            checkTargetCap(sender, entities, MAX_KILL_ENTITIES, CorePermissions.Essentials.KILL_COMMAND_MANY, "essentials.kill.too-many")
            if (entities.isEmpty()) {
                sender.sendTranslated("essentials.kill.none-type", "type" to typeName)
                return@anyExecutor
            }

            entities.forEach(::killEntity)
            sender.sendTranslated("essentials.kill.killed-type", "count" to entities.size, "type" to typeName)
        }
    })
}

// ---------------------------------------------------------------- effect

private const val DEFAULT_EFFECT_SECONDS = 30

private fun effectName(effect: PotionEffect): Component = variableTranslatable(effect.translationKey())

/** The name of the only target, or the number of targets, in the language of [receiver]. */
private fun effectTargets(receiver: CommandSender, targets: Collection<Entity>): Component =
    if (targets.size == 1) {
        targets.first().nameComponent()
    } else {
        receiver.translate("essentials.effect.targets", "count" to targets.size)
    }

/** `/effect` after the vanilla tree: seconds or `infinite`, amplifier 0..255, particles shown by default. */
fun effectCommand() = commandTree("effect") {
    withPermission(CorePermissions.Essentials.EFFECT_COMMAND)

    literalArgument("list") {
        anyExecutor { sender, _ ->
            val player = sender.requirePlayer()
            val effects = player.activeEffects
            if (effects.isEmpty()) player.failTranslated("essentials.effect.clear-self-none")

            player.sendTranslated(
                "essentials.effect.list-self",
                "count" to effects.size,
                "effects" to effects.joinToComponent { effectName(it.potion().effect()) },
            )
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
            if (player.activeEffects.isEmpty()) player.failTranslated("essentials.effect.clear-self-none")
            player.clearEffects()
            player.sendTranslated("essentials.effect.clear-self")
        }

        entitiesArgument("targets") {
            anyExecutor { sender, args ->
                val targets: List<Entity> = args.get("targets")
                targets.forEach(Entity::clearEffects)
                sender.sendTranslated("essentials.effect.clear-all", "targets" to effectTargets(sender, targets))
            }

            potionEffectArgument("effect") {
                anyExecutor { sender, args ->
                    val targets: List<Entity> = args.get("targets")
                    val effect: PotionEffect = args.get("effect")
                    targets.forEach { it.removeEffect(effect) }
                    sender.sendTranslated(
                        "essentials.effect.clear-effect",
                        "effect" to effectName(effect),
                        "targets" to effectTargets(sender, targets),
                    )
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

    val level = if (amplifier > 0) {
        sender.translate("essentials.effect.give-level", "level" to amplifier + 1)
    } else {
        Component.empty()
    }
    val durationText = if (seconds == null) {
        sender.translate("essentials.effect.duration-infinite")
    } else {
        sender.translate("essentials.effect.duration-seconds", "seconds" to seconds)
    }

    sender.sendTranslated(
        "essentials.effect.give",
        "effect" to effectName(effect),
        "level" to level,
        "duration" to durationText,
        "targets" to effectTargets(sender, targets),
    )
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
        ?: sender.failTranslated("essentials.summon.no-world")
    val pos: Vec = args.get("pos")
    summon(sender, args.get("entity"), instance, Pos(pos, source?.position?.yaw() ?: 0f, source?.position?.pitch() ?: 0f), amount)
}

private fun summon(sender: CommandSender, type: EntityType, instance: Instance, position: Pos, amount: Int) {
    if (type == EntityType.PLAYER) sender.failTranslated("essentials.summon.not-summonable")

    repeat(amount) {
        val entity = if (type == EntityType.ITEM || type == EntityType.LIGHTNING_BOLT) Entity(type) else LivingEntity(type)
        entity.setInstance(instance, position)
    }

    sender.sendTranslated(
        "essentials.summon.success",
        "count" to amount,
        "entity" to variableTranslatable(type.translationKey()),
    )
}

// ---------------------------------------------------------------- ride

/** `/ride <target> mount <vehicle>|dismount` after the vanilla tree, plus `/ride <target>` for oneself. */
fun rideCommand() = commandTree("ride") {
    withPermission(CorePermissions.Essentials.RIDE_COMMAND)
    entityArgument("target") {
        anyExecutor { sender, args ->
            val player = sender.requirePlayer()
            val target: Entity = args.get("target")
            mount(player, player, target)
            player.sendTranslated("essentials.ride.riding", "vehicle" to target.nameComponent())
        }

        literalArgument("mount") {
            entityArgument("vehicle") {
                anyExecutor { sender, args ->
                    val target: Entity = args.get("target")
                    val vehicle: Entity = args.get("vehicle")
                    mount(sender, target, vehicle)
                    sender.sendTranslated(
                        "essentials.ride.mounted",
                        "rider" to target.nameComponent(),
                        "vehicle" to vehicle.nameComponent(),
                    )
                }
            }
        }

        literalArgument("dismount") {
            anyExecutor { sender, args ->
                val target: Entity = args.get("target")
                val vehicle = target.vehicle
                    ?: sender.failTranslated("essentials.ride.not-riding", "rider" to target.nameComponent())
                vehicle.removePassenger(target)
                sender.sendTranslated("essentials.ride.dismounted", "rider" to target.nameComponent())
            }
        }
    }
}

/** Vanilla's checks of `/ride … mount`: no self, no players as vehicle, no loops, same instance. */
private fun mount(sender: CommandSender, target: Entity, vehicle: Entity) {
    if (target == vehicle) sender.failTranslated("essentials.ride.loop")
    if (vehicle is Player) sender.failTranslated("essentials.ride.vehicle-is-player")
    target.vehicle?.let { current ->
        sender.failTranslated(
            "essentials.ride.already-riding",
            "rider" to target.nameComponent(),
            "vehicle" to current.nameComponent(),
        )
    }
    if (target.instance != vehicle.instance) sender.failTranslated("essentials.ride.wrong-dimension")

    var current: Entity? = vehicle
    while (current != null) {
        if (current == target) sender.failTranslated("essentials.ride.loop")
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
                            val (entity, attribute) = attributeOf(sender, args)
                            val value: Double = args.get("value")
                            entity.getAttribute(attribute).baseValue = value
                            sendBaseSet(sender, entity, attribute, value)
                        }
                    }
                }
                literalArgument("reset") {
                    anyExecutor { sender, args ->
                        val (entity, attribute) = attributeOf(sender, args)
                        entity.getAttribute(attribute).baseValue = attribute.defaultValue()
                        sendBaseSet(sender, entity, attribute, attribute.defaultValue())
                    }
                }
            }

            literalArgument("modifier") {
                literalArgument("add") {
                    resourceLocationArgument("id") {
                        doubleArgument("value") {
                            multiLiteralArgument("operation", "add_value", "add_multiplied_base", "add_multiplied_total") {
                                anyExecutor { sender, args ->
                                    val (entity, attribute) = attributeOf(sender, args)
                                    val id: Key = args.get("id")
                                    val instance = entity.getAttribute(attribute)
                                    if (instance.modifiers().any { it.id() == id }) {
                                        sender.failTranslated(
                                            "essentials.attribute.modifier-exists",
                                            *modifierPlaceholders(id, entity, attribute),
                                        )
                                    }
                                    val operation = AttributeOperation.valueOf(args.get<String>("operation").uppercase())
                                    instance.addModifier(AttributeModifier(id, args.get<Double>("value"), operation))
                                    sender.sendTranslated(
                                        "essentials.attribute.modifier-added",
                                        *modifierPlaceholders(id, entity, attribute),
                                    )
                                }
                            }
                        }
                    }
                }

                literalArgument("remove") {
                    resourceLocationArgument("id") {
                        anyExecutor { sender, args ->
                            val (entity, attribute) = attributeOf(sender, args)
                            val id: Key = args.get("id")
                            entity.getAttribute(attribute).removeModifier(id)
                                ?: sender.failTranslated(
                                    "essentials.attribute.modifier-missing",
                                    *modifierPlaceholders(id, entity, attribute),
                                )
                            sender.sendTranslated(
                                "essentials.attribute.modifier-removed",
                                *modifierPlaceholders(id, entity, attribute),
                            )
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

private fun attributeOf(sender: CommandSender, args: CommandArguments): Pair<LivingEntity, Attribute> {
    val entity = args.get<Entity>("target").requireLiving(sender)
    return entity to args.get<Attribute>("attribute")
}

private fun attributeComponent(attribute: Attribute): Component = variableTranslatable(attribute.translationKey())

/** The placeholders `id`, `attribute` and `target` of the modifier messages. */
private fun modifierPlaceholders(id: Key, entity: Entity, attribute: Attribute) = arrayOf<Pair<String, Any?>>(
    "id" to id.asString(),
    "attribute" to attributeComponent(attribute),
    "target" to entity.nameComponent(),
)

private fun attributeGet(sender: CommandSender, args: CommandArguments, base: Boolean) {
    val (entity, attribute) = attributeOf(sender, args)
    val instance = entity.getAttribute(attribute)
    val scale = args.getOptional<Double>("scale")
    val value = if (base) instance.baseValue else instance.value

    val key = when {
        base && scale != null -> "essentials.attribute.base-value-scaled"
        base -> "essentials.attribute.base-value"
        scale != null -> "essentials.attribute.value-scaled"
        else -> "essentials.attribute.value"
    }
    sender.sendTranslated(
        key,
        "attribute" to attributeComponent(attribute),
        "target" to entity.nameComponent(),
        "value" to value.toString(),
        "scaled" to scale?.let { (value * it).toString() },
    )
}

private fun modifierGet(sender: CommandSender, args: CommandArguments) {
    val (entity, attribute) = attributeOf(sender, args)
    val id: Key = args.get("id")
    val modifier = entity.getAttribute(attribute).modifiers().firstOrNull { it.id() == id }
        ?: sender.failTranslated("essentials.attribute.modifier-missing", *modifierPlaceholders(id, entity, attribute))
    val scale = args.getOptional<Double>("scale")

    sender.sendTranslated(
        if (scale != null) "essentials.attribute.modifier-value-scaled" else "essentials.attribute.modifier-value",
        *modifierPlaceholders(id, entity, attribute),
        "value" to modifier.amount().toString(),
        "scaled" to scale?.let { (modifier.amount() * it).toString() },
    )
}

private fun sendBaseSet(sender: CommandSender, entity: Entity, attribute: Attribute, value: Double) {
    sender.sendTranslated(
        "essentials.attribute.base-set",
        "attribute" to attributeComponent(attribute),
        "target" to entity.nameComponent(),
        "value" to value.toString(),
    )
}

// ---------------------------------------------------------------- damage / hurt / strike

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
    val target = args.get<Entity>("target").requireLiving(sender)
    val amount: Float = args.get("amount")
    if (!target.damage(Damage(type, source, attacker, at ?: source?.position, amount))) {
        sender.failTranslated("essentials.damage.not-damageable")
    }
    sender.sendTranslated("essentials.damage.dealt", "target" to target.nameComponent(), "amount" to amount.toString())
}

internal fun CommandAPICommand.configureHurt() {
    withArguments(EntitiesArgument("targets"), FloatArgument("amount", min = 0f))
    anyExecutor { sender, args ->
        val targets = args.get<List<Entity>>("targets").filterIsInstance<LivingEntity>()
        if (targets.isEmpty()) sender.failTranslated("essentials.hurt.no-damageable")
        val amount: Float = args.get("amount")
        targets.forEach { it.damage(DamageType.GENERIC, amount) }
        sender.sendTranslated(
            "essentials.hurt.hurt",
            *targetPlaceholders(sender.language(), targets, TargetNoun.ENTITIES),
            "amount" to amount,
        )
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

        sender.sendTranslated("essentials.strike.struck", "count" to players.size)
    }
}
