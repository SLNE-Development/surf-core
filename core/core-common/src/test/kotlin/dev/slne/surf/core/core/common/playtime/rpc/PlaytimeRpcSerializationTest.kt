package dev.slne.surf.core.core.common.playtime.rpc

import dev.slne.surf.core.api.playtime.session.PlaytimeFilter
import dev.slne.surf.core.api.playtime.session.PlaytimeSession
import dev.slne.surf.core.api.playtime.session.PlaytimeStreak
import dev.slne.surf.core.core.common.playtime.payout.PlaytimePayoutKind
import dev.slne.surf.rabbitmq.api.InternalRabbitMQ
import dev.slne.surf.rabbitmq.api.RabbitMQApi
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.*
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.modules.EmptySerializersModule
import kotlinx.serialization.serializer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Round trips of the [PlaytimeRpcService] payloads that rely on contextual serializers.
 */
@OptIn(InternalRabbitMQ::class, ExperimentalSerializationApi::class)
class PlaytimeRpcSerializationTest {
    private val cbor = RabbitMQApi.createCbor(EmptySerializersModule())

    private fun <T> roundTrip(serializer: KSerializer<T>, value: T): T =
        cbor.decodeFromByteArray(serializer, cbor.encodeToByteArray(serializer, value))

    @Test
    fun `filter with restrictions survives a round trip`() {
        val filter = PlaytimeFilter(
            from = LocalDateTime.parse("2026-11-02T00:00:00"),
            to = LocalDateTime.parse("2026-11-03T00:00:00"),
            servers = setOf("Survival Events"),
            categories = emptySet(),
            players = setOf(UUID.randomUUID(), UUID.randomUUID())
        )

        assertEquals(filter, roundTrip(PlaytimeFilter.serializer(), filter))
    }

    @Test
    fun `filter without restrictions survives a round trip`() {
        val filter = PlaytimeFilter(
            from = LocalDateTime.parse("2026-11-02T00:00:00"),
            to = LocalDateTime.parse("2026-11-03T00:00:00")
        )

        assertEquals(filter, roundTrip(PlaytimeFilter.serializer(), filter))
    }

    @Test
    fun `playtime per player built from a fastutil map survives a round trip`() {
        val playtime = Object2LongOpenHashMap<UUID>().apply {
            put(UUID.randomUUID(), 3600)
            put(UUID.randomUUID(), 61)
        }

        val decoded = roundTrip(cbor.serializersModule.serializer<Map<UUID, Long>>(), playtime)

        assertEquals(HashMap(playtime), HashMap(decoded))
    }

    @Test
    fun `payout marks by kind survive a round trip`() {
        val marks = mapOf(PlaytimePayoutKind.PAYCHECK to 7200L, PlaytimePayoutKind.EVENT_COIN to 3600L)

        assertEquals(marks, roundTrip(cbor.serializersModule.serializer<Map<PlaytimePayoutKind, Long>>(), marks))
    }

    @Test
    fun `login streak updates by player survive a round trip`() {
        val first = UUID.randomUUID()
        val second = UUID.randomUUID()
        val updates: Map<UUID, LoginStreakUpdate> = mapOf(
            first to LoginStreakUpdate.Created(PlaytimeStreak(first, 3, 3, LocalDate.parse("2026-12-10"))),
            second to LoginStreakUpdate.Updated(PlaytimeStreak(second, 1, 9, null)),
        )

        assertEquals(updates, roundTrip(cbor.serializersModule.serializer<Map<UUID, LoginStreakUpdate>>(), updates))
        val players = setOf(first, second)
        assertEquals(players, roundTrip(cbor.serializersModule.serializer<Set<UUID>>(), players))
    }

    @Test
    fun `a batch of sessions survives a round trip`() {
        val start = LocalDateTime.parse("2026-12-10T18:00:00")
        val sessions = listOf(
            PlaytimeSession(UUID.randomUUID(), UUID.randomUUID(), "survival01", "survival", start, start.plusMinutes(5)),
            PlaytimeSession(UUID.randomUUID(), UUID.randomUUID(), "lobby01", "lobby", start, start.plusHours(2)),
        )

        val decoded = roundTrip(cbor.serializersModule.serializer<List<PlaytimeSession>>(), sessions)

        assertEquals(sessions.map { it.sessionId to it.durationSeconds }, decoded.map { it.sessionId to it.durationSeconds })
        assertEquals(sessions.map { it.playerUuid }, decoded.map { it.playerUuid })
    }
}
