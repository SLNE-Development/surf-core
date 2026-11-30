package dev.slne.surf.core.core.common.discordlink

import dev.slne.surf.redis.request.RedisRequest
import dev.slne.surf.redis.request.RedisResponse
import kotlinx.serialization.Serializable

/**
 * Asks the surf-discord bot whether [discordUserId] is a member of one of its Discord servers.
 *
 * **The bot identifies this request by its class name**, so surf-discord declares the same two
 * classes in the same package (formerly `dev.slne.surf.freebuild.whitelist.redis.request`). Moving
 * or renaming them needs the same change in surf-discord.
 */
@Serializable
data class DiscordMemberShipRequest(
    val discordUserId: Long
) : RedisRequest()

/** The bot's answer to [DiscordMemberShipRequest]. */
@Serializable
data class DiscordMemberShipResponse(
    val isMember: Boolean
) : RedisResponse()
