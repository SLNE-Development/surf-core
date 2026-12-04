package dev.slne.surf.core.core.common.server

import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.state.SurfServerState
import java.net.InetSocketAddress
import java.time.OffsetDateTime
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ServerDataTest {
    // The wire form keeps the instant in the system's zone.
    private val startedAt: OffsetDateTime = LocalDateTime.of(2026, 1, 2, 3, 4, 5).atZone(ZoneId.systemDefault()).toOffsetDateTime()
    private val backend = SurfServerData(
        "lobby01", "Lobby 1", "lobby", UUID(1, 2), SurfServerState.RUNNING, 50, startedAt,
    )
    private val proxy = SurfProxyServerData(
        "proxy01", "Proxy 1", "proxy", UUID(3, 4), SurfServerState.STARTING, 500, startedAt,
        InetSocketAddress.createUnresolved("proxy01.internal", 25577),
    )

    @Test
    fun `keeps the 3_0 serial names, so 3_0 and 3_1 servers read each other's entries`() {
        val json = Json.encodeToJsonElement(ServerData.serializer(), backend).jsonObject
        assertEquals("dev.slne.surf.core.api.server.SurfServer", json["type"]?.jsonPrimitive?.content)

        val proxyJson = Json.encodeToJsonElement(ServerData.serializer(), proxy).jsonObject
        assertEquals("dev.slne.surf.core.api.server.SurfProxyServer", proxyJson["type"]?.jsonPrimitive?.content)
    }

    @Test
    fun `decodes an entry written by a 3_0 server`() {
        // The 3.0 data class wrote exactly these keys; the uuid and startedAt formats are taken from
        // the surf-api serializers both versions share.
        val encoded = Json.encodeToJsonElement(ServerData.serializer(), backend).jsonObject
        val encodedUuid = encoded["uuid"]
        val encodedStart = encoded["startedAt"]
        val written30 = """{"type":"dev.slne.surf.core.api.server.SurfServer","name":"lobby01","displayName":"Lobby 1",""" +
            """"category":"lobby","uuid":$encodedUuid,"state":"RUNNING","maxPlayers":50,"startedAt":$encodedStart}"""
        assertEquals(backend, Json.decodeFromString(ServerData.serializer(), written30))

        assertEquals(setOf("type", "name", "displayName", "category", "uuid", "state", "maxPlayers", "startedAt"), encoded.keys)
    }

    @Test
    fun `round-trips both kinds through the polymorphic wire form`() {
        for (server in listOf<ServerData>(backend, proxy)) {
            val decoded = Json.decodeFromString(ServerData.serializer(), Json.encodeToString(ServerData.serializer(), server))
            assertEquals(server, decoded)
        }
        val registration = ServerRegistration(backend, 42)
        assertEquals(
            registration,
            Json.decodeFromString(ServerRegistration.serializer(), Json.encodeToString(ServerRegistration.serializer(), registration)),
        )
    }

    @Test
    fun `toData keeps surf-core's own instances and copies foreign implementations`() {
        assertSame(backend, (backend as CommonSurfServer).toData())

        val foreign = object : SurfServer by backend {}
        val copied = foreign.toData()
        assertEquals(backend, copied)
    }

    @Test
    fun `derived members follow the snapshot`() {
        assertTrue(backend.isJoinable)
        assertTrue(backend.isIn("lobby"))
        assertTrue(!proxy.isJoinable)
        assertEquals(SurfServerState.STOPPING, backend.withState(SurfServerState.STOPPING).state)
    }
}
