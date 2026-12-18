package dev.slne.surf.core.api.nametag.nametag

/**
 * When the name above a player's head is shown to a viewer.
 *
 * The nametag feature puts every player into a team of their own for each viewer, so no two players
 * share a team: [HIDE_FOR_OTHER_TEAMS] hides the nametag like [NEVER], and [HIDE_FOR_OWN_TEAM]
 * shows it like [ALWAYS].
 */
public enum class NametagVisibility {
    ALWAYS,
    NEVER,
    HIDE_FOR_OTHER_TEAMS,
    HIDE_FOR_OWN_TEAM
}
