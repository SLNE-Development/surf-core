package dev.slne.surf.core.core.client.player

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.api.player.SurfHistoryApi
import dev.slne.surf.core.core.client.player.rpc.historyRpcService
import dev.slne.surf.core.core.client.player.rpc.playerRpcService
import dev.slne.surf.core.core.client.util.resolvePlayerName
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.core.common.player.PlayerSessionService
import java.time.OffsetDateTime
import java.util.*

/**
 * When a player was last seen: "now" for an online player [visible] to whoever asks, otherwise the
 * [stored] time of their last join or leave, so a hidden (vanished) player looks offline and the
 * answer does not move while they stay online.
 */
internal suspend fun lastSeenAnswer(
    online: Boolean,
    visible: Boolean,
    now: () -> OffsetDateTime = OffsetDateTime::now,
    stored: suspend () -> OffsetDateTime?,
): OffsetDateTime? = if (online && visible) now() else stored()

@AutoService(SurfHistoryApi::class)
class SurfHistoryApiImpl : SurfHistoryApi {
    override suspend fun firstSeen(uuid: UUID): OffsetDateTime? =
        PlayerSessionService.find(uuid)?.firstSeen ?: playerRpcService.findByUuid(uuid)?.firstSeen

    override suspend fun lastSeen(uuid: UUID): OffsetDateTime? =
        lastSeenAnswer(online = PlayerSessionService.find(uuid) != null, visible = true) { storedLastSeen(uuid) }

    override suspend fun lastSeen(uuid: UUID, viewer: PlayerViewer): OffsetDateTime? = lastSeenAnswer(
        online = PlayerSessionService.find(uuid) != null,
        visible = PlayerVisibility.network.canSee(viewer, uuid),
    ) { storedLastSeen(uuid) }

    private suspend fun storedLastSeen(uuid: UUID) = playerRpcService.findByUuid(uuid)?.lastSeen

    override suspend fun lastKnownName(uuid: UUID): String? = resolvePlayerName(uuid)

    override suspend fun hasPlayedBefore(uuid: UUID): Boolean =
        PlayerSessionService.find(uuid) != null || playerRpcService.findByUuid(uuid) != null

    override suspend fun lastServerName(uuid: UUID): String? =
        PlayerSessionService.find(uuid)?.currentServerName ?: playerRpcService.findByUuid(uuid)?.latestServer

    override suspend fun nameHistory(uuid: UUID) = historyRpcService.findNameHistory(uuid)
    override suspend fun ipHistory(uuid: UUID) = historyRpcService.findIpHistory(uuid)
    override suspend fun textureHistory(uuid: UUID) = historyRpcService.findTextureHistory(uuid)
}
