package dev.slne.surf.core.api.clan.member

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.text
import dev.slne.surf.core.api.clan.permission.ClanPermission
import java.util.*
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.ComponentLike

/**
 * Represents the hierarchical roles within a clan.
 *
 * Each role has an associated display name and a set of permissions that determine
 * what actions members with that role can perform. Roles are ordered from lowest
 * to highest authority: [MEMBER], [OFFICER], [LEADER], [OWNER].
 *
 * @property displayName the German name of the role in its colour; for a player render
 * [translationKey] in their language instead (`SurfTranslationsApi.translate(language, role.translationKey)`)
 * and keep the colour of this component
 * @property permissions the set of permissions granted to this role
 */
public enum class ClanMemberRole(
    public val displayName: Component,
    vararg permissions: ClanPermission,
) : ComponentLike {

    /**
     * Basic member role with no special permissions.
     */
    MEMBER(
        text("Mitglied", Colors.YELLOW)
    ),

    /**
     * Officer role with permissions to invite and kick members.
     */
    OFFICER(
        text("Offizier", Colors.GOLD),
        ClanPermission.INVITE,
        ClanPermission.KICK,
    ),

    /**
     * Leader role with extended management permissions including promotion and demotion.
     */
    LEADER(
        text("Anführer", Colors.RED),
        ClanPermission.INVITE,
        ClanPermission.KICK,
        ClanPermission.DEMOTE,
        ClanPermission.PROMOTE,
        ClanPermission.DISCORD
    ),

    /**
     * Owner role with full administrative permissions including the ability to disband the clan.
     */
    OWNER(
        text("Besitzer", Colors.RED),
        ClanPermission.DISBAND,
        ClanPermission.INVITE,
        ClanPermission.KICK,
        ClanPermission.DEMOTE,
        ClanPermission.PROMOTE,
        ClanPermission.DISCORD,
        ClanPermission.OPTIONS_TAG_COLOR
    );

    /** The surf-core text of the role's name (`clan.role.member`, …), plain text without colour. */
    public val translationKey: String get() = "clan.role.${name.lowercase()}"

    private val permissions = EnumSet.noneOf(ClanPermission::class.java).apply {
        addAll(permissions.toSet())
    }

    /**
     * Checks if there is a higher role available for promotion.
     *
     * @return `true` if this role can be promoted, `false` if it's already at the maximum non-owner level
     */
    public fun hasNextRole(): Boolean = this != LEADER && this != OWNER

    /**
     * Checks if there is a lower role available for demotion.
     *
     * @return `true` if this role can be demoted, `false` if it's already at the minimum level
     */
    public fun hasPreviousRole(): Boolean = this != MEMBER

    /**
     * Returns the next higher role in the hierarchy.
     *
     * Promotions follow this path: MEMBER → OFFICER → LEADER.
     * [LEADER] and [OWNER] cannot be promoted further and return themselves.
     *
     * @return the next role, or the current role if already at maximum
     */
    public fun nextRole(): ClanMemberRole = when (this) {
        MEMBER -> OFFICER
        OFFICER -> LEADER
        LEADER -> LEADER
        OWNER -> OWNER
    }

    /**
     * Returns the next lower role in the hierarchy.
     *
     * Demotions follow this path: LEADER → OFFICER → MEMBER.
     * [MEMBER] and [OWNER] cannot be demoted further and return themselves.
     *
     * @return the previous role, or the current role if already at minimum
     */
    public fun previousRole(): ClanMemberRole = when (this) {
        MEMBER -> MEMBER
        OFFICER -> MEMBER
        LEADER -> OFFICER
        OWNER -> OWNER
    }

    /**
     * Checks if this role has the specified permission.
     *
     * @param permission the permission to check
     * @return `true` if this role includes the permission, `false` otherwise
     */
    public fun hasPermission(permission: ClanPermission): Boolean = permissions.contains(permission)

    /**
     * Returns the display name component for use with Adventure text APIs.
     *
     * @return the display name as a component
     */
    override fun asComponent(): Component = displayName
}