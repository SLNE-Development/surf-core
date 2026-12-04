package dev.slne.surf.core.paper.deathmessages.deathmessages

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import kotlin.random.Random
import kotlin.reflect.KClass
import net.kyori.adventure.text.Component
import org.bukkit.entity.*
import org.bukkit.event.entity.EntityDamageEvent.DamageCause

/**
 * The random death messages. Every kind of death has [DeathMessage.variants] texts
 * `<key>.1` … `<key>.<variants>` in `i18n/deathmessages/de.yml` and `en.yml`; [choose] picks one variant per
 * death, which [DeathMessage.render] then renders for each receiver in their language.
 */
object DeathMessageProvider {

    /** One kind of death message: the texts `<keyPrefix>.1` … `<keyPrefix>.<variants>`. */
    private class Kind(val keyPrefix: String, val variants: Int)

    private fun cause(name: String, variants: Int = 1) = Kind("deathmessages.death.$name", variants)
    private fun killer(name: String, variants: Int = 1) = Kind("deathmessages.killer.$name", variants)

    private val causeMessages = mapOf(
        DamageCause.FALL to cause("fall", 2),
        DamageCause.VOID to cause("void", 3),
        DamageCause.WORLD_BORDER to cause("world-border", 3),
        DamageCause.THORNS to cause("thorns"),
        DamageCause.SUICIDE to cause("suicide"),
        DamageCause.SUFFOCATION to cause("suffocation", 2),
        DamageCause.STARVATION to cause("starvation", 2),
        DamageCause.POISON to cause("poison", 2),
        DamageCause.MAGIC to cause("magic", 2),
        DamageCause.LIGHTNING to cause("lightning", 2),
        DamageCause.LAVA to cause("lava", 2),
        DamageCause.FIRE to cause("fire", 2),
        DamageCause.FIRE_TICK to cause("fire-tick"),
        DamageCause.DROWNING to cause("drowning", 2),
        DamageCause.CRAMMING to cause("cramming"),
        DamageCause.DRAGON_BREATH to cause("dragon-breath"),
        DamageCause.CONTACT to cause("contact"),
        DamageCause.FREEZE to cause("freeze"),
        DamageCause.WITHER to cause("wither", 3),
        DamageCause.SONIC_BOOM to cause("sonic-boom", 2),
    )

    /**
     * Messages by the killing entity, checked in this order (the first type the killer is an
     * instance of wins, so subtypes such as [Drowned] come before [Zombie]).
     */
    private val killerMessages: List<Pair<KClass<out Entity>, Kind>> = listOf(
        Player::class to killer("player"),
        Creeper::class to killer("creeper", 3),
        Drowned::class to killer("drowned"),
        Zombie::class to killer("zombie", 2),
        Stray::class to killer("stray"),
        WitherSkeleton::class to killer("wither-skeleton", 2),
        Skeleton::class to killer("skeleton"),
        Wither::class to killer("wither", 3),
        EnderDragon::class to killer("ender-dragon", 2),
        Ghast::class to killer("ghast"),
        TNTPrimed::class to killer("tnt"),
        Spider::class to killer("spider"),
        Wolf::class to killer("wolf"),
        Blaze::class to killer("blaze"),
        Bee::class to killer("bee"),
        Enderman::class to killer("enderman"),
        IronGolem::class to killer("iron-golem"),
        Ravager::class to killer("ravager"),
        PiglinBrute::class to killer("piglin-brute"),
        Piglin::class to killer("piglin"),
        Phantom::class to killer("phantom"),
        Silverfish::class to killer("silverfish", 2),
        Hoglin::class to killer("hoglin"),
        Creaking::class to killer("creaking", 3),
        Vex::class to killer("vex"),
        PufferFish::class to killer("pufferfish"),
        Evoker::class to killer("evoker"),
        Warden::class to killer("warden", 2),
        Breeze::class to killer("breeze"),
        Llama::class to killer("llama"),
        Goat::class to killer("goat"),
        Shulker::class to killer("shulker"),
    )

    private val default = Kind("deathmessages.death.default", 1)

    /**
     * Every message key [choose] can pick: `<prefix>.1` … `<prefix>.<variants>` of each kind and
     * the default key (checked against the text files in a test).
     */
    internal val keys: List<String>
        get() = (causeMessages.values + killerMessages.map { it.second })
            .flatMap { kind -> (1..kind.variants).map { "${kind.keyPrefix}.$it" } } + default.keyPrefix

    /** The key prefixes of the kinds with variants, so a test can find a variant beyond the count. */
    internal val variantPrefixes: Set<String>
        get() = (causeMessages.values + killerMessages.map { it.second }).mapTo(hashSetOf()) { it.keyPrefix }

    /**
     * A chosen death message: the translation [key] with the dead [player] and the [killer] (only
     * used by the texts of player kills) as component placeholders.
     */
    class DeathMessage(val key: String, private val player: Component, private val killer: Component?) {
        /** This message in [language]. */
        fun render(language: String): Component =
            SurfTranslations.translate(language, key, "player" to player, "killer" to killer)
    }

    /** Picks the message for the death of [player] by [cause] and [killer], once per death. */
    fun choose(player: Player, cause: DamageCause?, killer: Entity?): DeathMessage {
        val kind = killer?.let { entity -> killerMessages.firstOrNull { (type, _) -> type.isInstance(entity) }?.second }
            ?: causeMessages[cause]
            ?: default

        val key = if (kind === default) kind.keyPrefix else "${kind.keyPrefix}.${Random.nextInt(kind.variants) + 1}"
        val killerName = when (killer) {
            null -> null
            is Player -> killer.displayName().colorIfAbsent(Colors.VARIABLE_VALUE)
            else -> Component.translatable(killer.type.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
        }

        return DeathMessage(key, player.displayName().colorIfAbsent(Colors.VARIABLE_VALUE), killerName)
    }
}
