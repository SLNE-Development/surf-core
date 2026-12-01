package dev.slne.surf.core.core.client.clan.command

/**
 * The direction a member's role is moved in; [area] is the translation key area of its texts
 * (`clan.promote.*`, `clan.demote.*`).
 */
enum class RoleChange(val area: String) {
    PROMOTED("clan.promote"),
    DEMOTED("clan.demote")
}
