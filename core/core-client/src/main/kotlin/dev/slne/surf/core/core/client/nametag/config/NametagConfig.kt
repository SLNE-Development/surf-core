package dev.slne.surf.core.core.client.nametag.config

import dev.slne.surf.core.api.nametag.nametag.NametagVisibility
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import dev.slne.surf.core.core.client.nametag.platform.NametagPlatform
import dev.slne.surf.core.core.client.nametag.service.NametagService
import net.kyori.adventure.text.format.NamedTextColor
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Comment

/**
 * How nametags are rendered.
 *
 * Nametags are scoreboard teams sent to each viewer separately: every player is in a team of their
 * own for every viewer, so no two players ever share a team. The team-relative options therefore
 * collapse: [nameTagVisibility] `HIDE_FOR_OTHER_TEAMS` behaves like `NEVER` and `HIDE_FOR_OWN_TEAM`
 * like `ALWAYS`; [collisionRule] `PUSH_OTHER_TEAMS` behaves like `ALWAYS` and `PUSH_OWN_TEAM` like
 * `NEVER`; [optionData] only acts within a team and has no visible effect. The values stay accepted
 * so stored configs keep loading.
 *
 * A client keeps a player name in one team only. If another plugin (or `/team`) puts a player into
 * a real scoreboard team, whichever team packet reaches a viewer last wins, so either the nametag
 * (prefix, clan tag) or the other plugin's team colour disappears for that viewer. On Paper the
 * nametag comes back once the other team lets the player go (`ForeignTeamListener`).
 */
@ConfigSerializable
data class NametagConfig(
    @param:Comment("Visibility of nametags. Use ALWAYS or NEVER. Every player is in a team of their own, so HIDE_FOR_OTHER_TEAMS acts like NEVER and HIDE_FOR_OWN_TEAM like ALWAYS.")
    val nameTagVisibility: NametagVisibility = NametagVisibility.ALWAYS,

    @param:Comment("Collision rule of nametags. Use ALWAYS or NEVER. Every player is in a team of their own, so PUSH_OTHER_TEAMS acts like ALWAYS and PUSH_OWN_TEAM like NEVER.")
    val collisionRule: NametagCollisionRule = NametagCollisionRule.ALWAYS,

    @param:Comment("Color of player names in nametags. Options: BLACK, DARK_BLUE, DARK_GREEN, DARK_AQUA, DARK_RED, DARK_PURPLE, GOLD, GRAY, DARK_GRAY, BLUE, GREEN, AQUA, RED, LIGHT_PURPLE, YELLOW, WHITE")
    val nameColor: NamedTextColor = NamedTextColor.GRAY,

    @param:Comment("Option data of nametags. Options: NONE, FRIENDLY_FIRE, FRIENDLY_CAN_SEE_INVISIBLE, ALL. These flags only act between players in the same team; every player is in a team of their own, so they have no effect.")
    val optionData: NametagOptionData = NametagOptionData.NONE
) {
    /**
     * Stored in the config store as feature `nametag`; the former `config.yml` is migrated once.
     * Edits (`/surfcore config set nametag name-color RED`) re-render every nametag at runtime.
     */
    companion object {
        const val FEATURE = "nametag"

        lateinit var stored: StoredConfig<NametagConfig>
            private set

        suspend fun init() {
            stored = ConfigStore.register(FEATURE, legacyFile = NametagPlatform.dataPath.resolve("config.yml"))
            stored.onChange { NametagService.refreshAll() }
        }

        /** The current config; read it each time, admins can edit it at runtime. */
        fun getConfig(): NametagConfig = stored.value
    }
}
