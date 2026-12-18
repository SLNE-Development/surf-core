package dev.slne.surf.core.api.clan.clan

import java.util.*

/**
 * Builder class for configuring optional properties when creating a clan.
 *
 * This class uses a fluent API to set optional clan properties such as tag color,
 * description, and Discord invite. Instances are created by [dev.slne.surf.core.api.clan.SurfClanApi.createClan].
 *
 * @property name the name of the clan being created
 * @property tag the tag of the clan being created
 * @property owner the UUID of the clan owner
 * @see dev.slne.surf.core.api.clan.SurfClanApi.createClan
 */
public class ClanCreateBuilder(
    public val name: String,
    public val tag: String,
    public val owner: UUID
) {
    /**
     * The color for the clan tag, or `null` to use the default color.
     */
    public var tagColor: ClanTagColor? = null
        private set

    /**
     * The optional description for the clan.
     */
    public var description: String? = null
        private set

    /**
     * The optional Discord invite link for the clan.
     */
    public var discordInvite: String? = null
        private set

    /**
     * Sets the color for the clan tag.
     *
     * @param tagColor the color to use for the clan tag
     * @return this builder for method chaining
     */
    public fun tagColor(tagColor: ClanTagColor): ClanCreateBuilder = apply { this.tagColor = tagColor }

    /**
     * Sets the description for the clan.
     *
     * @param description the clan description
     * @return this builder for method chaining
     */
    public fun description(description: String): ClanCreateBuilder = apply { this.description = description }

    /**
     * Sets the Discord invite link for the clan.
     *
     * @param discordInvite the Discord invite URL
     * @return this builder for method chaining
     */
    public fun discordInvite(discordInvite: String): ClanCreateBuilder = apply { this.discordInvite = discordInvite }
}