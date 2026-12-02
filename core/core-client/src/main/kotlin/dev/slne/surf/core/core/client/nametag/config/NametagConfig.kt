package dev.slne.surf.core.core.client.nametag.config

import dev.slne.surf.core.api.nametag.nametag.NametagVisibility
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import dev.slne.surf.core.core.client.nametag.platform.NametagPlatform
import dev.slne.surf.core.core.client.nametag.service.NametagService
import net.kyori.adventure.text.format.NamedTextColor
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Comment

@ConfigSerializable
data class NametagConfig(
    @param:Comment("Visibility of nametags. Options: ALWAYS, NEVER, HIDE_FOR_OTHER_TEAMS, HIDE_FOR_OWN_TEAM")
    val nameTagVisibility: NametagVisibility = NametagVisibility.ALWAYS,

    @param:Comment("Collision rule of nametags. Options: ALWAYS, NEVER, PUSH_OTHER_TEAMS, PUSH_OWN_TEAM")
    val collisionRule: NametagCollisionRule = NametagCollisionRule.ALWAYS,

    @param:Comment("Color of player names in nametags. Options: BLACK, DARK_BLUE, DARK_GREEN, DARK_AQUA, DARK_RED, DARK_PURPLE, GOLD, GRAY, DARK_GRAY, BLUE, GREEN, AQUA, RED, LIGHT_PURPLE, YELLOW, WHITE")
    val nameColor: NamedTextColor = NamedTextColor.GRAY,

    @param:Comment("Option data of nametags. Options: NONE, FRIENDLY_FIRE, FRIENDLY_CAN_SEE_INVISIBLE, ALL")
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
