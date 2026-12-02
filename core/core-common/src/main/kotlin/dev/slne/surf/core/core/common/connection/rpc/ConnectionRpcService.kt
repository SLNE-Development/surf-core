package dev.slne.surf.core.core.common.connection.rpc

import dev.slne.surf.core.api.connection.impl.DiscordConnection
import dev.slne.surf.core.api.connection.impl.TwitchConnection
import dev.slne.surf.rabbitmq.api.rpc.RpcService
import java.util.*

/** The Discord and Twitch accounts linked to Minecraft accounts, stored in `public.account`. */
@RpcService
interface ConnectionRpcService {
    /** The Discord account linked to [minecraftUuid], or `null` if there is none. */
    suspend fun findDiscordConnection(minecraftUuid: UUID): DiscordConnection?

    /**
     * The id of the Discord account linked to [minecraftUuid], or `null` if there is none. Unlike
     * [findDiscordConnection] it does not look the Discord name up, so it is cheap enough for the
     * `discord-link` join gate.
     */
    suspend fun findDiscordAccountId(minecraftUuid: UUID): Long?

    /** The Twitch account linked to [minecraftUuid], or `null` if there is none. */
    suspend fun findTwitchConnection(minecraftUuid: UUID): TwitchConnection?

    /** Removes the Minecraft account from the linked accounts of its user. */
    suspend fun deleteMinecraftLink(minecraftUuid: UUID): UnlinkResult
}
