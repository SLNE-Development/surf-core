package dev.slne.surf.core.core.client.minimap.config

import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Comment

/**
 * The player trackers of the minimap. Every switch is Paper only: Minestom servers do not track
 * players ([dev.slne.surf.core.core.client.minimap.platform.MinimapPlatform.tracksPlayers] is
 * false there), so the switches have no effect on them.
 */
@ConfigSerializable
data class TrackerConfig(
    @param:Comment("Shows every player on this server on everyone's map, like Xaero's everyone_tracks_everyone. Paper only.")
    val everyoneTracksEveryone: Boolean = false,

    @param:Comment("Shows players their friends. Paper only.")
    val friends: Boolean = false,

    @param:Comment("Shows players the members of their clan. Paper only.")
    val clanMembers: Boolean = false,
) {
    /**
     * Whether any switch shows players beyond view distance.
     */
    val isEnabled: Boolean get() = everyoneTracksEveryone || friends || clanMembers
}
