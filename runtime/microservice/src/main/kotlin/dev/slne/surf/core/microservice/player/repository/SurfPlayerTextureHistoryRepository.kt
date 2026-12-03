package dev.slne.surf.core.microservice.player.repository

import dev.slne.surf.core.api.player.history.texture.TextureHistory
import dev.slne.surf.core.api.player.history.texture.TextureHistoryEntry
import dev.slne.surf.core.microservice.player.table.SurfPlayerTexturesHistoriesTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.SortOrder
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.insert
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.select
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import java.time.OffsetDateTime
import java.util.*
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Skins players joined with. Every function must be called inside a transaction. */
object SurfPlayerTextureHistoryRepository {
    /** Adds the skin unless its hash is already the latest entry of the player. */
    suspend fun addIfChanged(uuid: UUID, texture: String, signature: String, now: OffsetDateTime) {
        val hash = skinHash(texture) ?: return
        if (latestHash(uuid) == hash) return

        SurfPlayerTexturesHistoriesTable.insert {
            it[playerUuid] = uuid
            it[textureHash] = hash
            it[textureValue] = texture
            it[textureSignature] = signature
            it[lastSeen] = now
        }
    }

    /**
     * The skin hash of the most recently seen entry, as [TextureHistory.getCurrentTexture] would
     * pick it. Reads only the hash, with the `(surf_player_uuid, last_seen)` index, instead of every
     * skin value and signature of the player.
     */
    private suspend fun latestHash(uuid: UUID): String? = with(SurfPlayerTexturesHistoriesTable) {
        select(textureHash)
            .where(playerUuid eq uuid)
            .orderBy(lastSeen to SortOrder.DESC, id to SortOrder.DESC)
            .limit(1)
            .firstOrNull()
            ?.get(textureHash)
    }

    suspend fun getTextureHistory(uuid: UUID): TextureHistory {
        val entries = SurfPlayerTexturesHistoriesTable.selectAll()
            .where(SurfPlayerTexturesHistoriesTable.playerUuid eq uuid).map {
                TextureHistoryEntry(
                    hash = it[SurfPlayerTexturesHistoriesTable.textureHash],
                    texture = it[SurfPlayerTexturesHistoriesTable.textureValue],
                    signature = it[SurfPlayerTexturesHistoriesTable.textureSignature],
                    lastSeen = it[SurfPlayerTexturesHistoriesTable.lastSeen]
                )
            }.toList()

        return TextureHistory(entries)
    }

    /** The last path segment of the skin URL in the base64 `textures` property, `null` without a skin. */
    fun skinHash(base64: String): String? = runCatching {
        val json = Json.parseToJsonElement(String(Base64.getDecoder().decode(base64)))
        json.jsonObject["textures"]?.jsonObject?.get("SKIN")?.jsonObject?.get("url")
            ?.jsonPrimitive?.content?.substringAfterLast("/")
    }.getOrNull()
}
