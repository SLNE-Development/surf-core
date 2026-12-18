package dev.slne.surf.core.core.client

import dev.slne.surf.core.core.client.feature.FeatureDescriptor
import dev.slne.surf.core.core.common.config.ConfigIdentity
import java.nio.file.Path
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class ClientStartupTest {
    private val log = mutableListOf<String>()
    private var enabled = listOf("core", "chat")
    private var redisFailure: Exception? = null

    private val steps = object : ClientStartup.Steps {
        override fun loadClient(dataPath: Path) {
            log += "load"
        }

        override suspend fun connectRabbit() {
            log += "rabbit"
        }

        override suspend fun startConfigStore(identity: ConfigIdentity, dataPath: Path) {
            log += "config:${identity.server}"
        }

        override suspend fun decideFeatures(features: List<FeatureDescriptor>, dataPath: Path): List<String> {
            log += "switches:${features.joinToString(",") { it.name }}"
            return enabled
        }

        override suspend fun connectRedis() {
            log += "redis"
            redisFailure?.let { throw it }
        }
    }

    private fun startup() = ClientStartup<String>(
        Path.of("data"),
        identity = { log += "identity"; ConfigIdentity("lobby01", "lobby") },
        descriptor = { FeatureDescriptor(it) },
        steps = steps,
    )

    @Test
    fun `features load after the switches and before Redis is frozen`() = runBlocking {
        val result = startup().load(listOf("core", "chat", "tab")) { features ->
            log += "features:${features.joinToString(",")}"
            features
        }

        assertEquals(listOf("core", "chat"), result)
        assertEquals(
            listOf("load", "rabbit", "identity", "config:lobby01", "switches:core,chat,tab", "features:core,chat", "redis"),
            log,
        )
    }

    @Test
    fun `enabled features keep the platform order`() = runBlocking {
        enabled = listOf("tab", "core")
        val result = startup().load(listOf("core", "chat", "tab")) { it }
        assertEquals(listOf("core", "tab"), result)
    }

    @Test
    fun `an aborted feature load does not connect Redis`() = runBlocking {
        val result = startup().load(listOf("core")) { null }
        assertNull(result)
        assertEquals(false, "redis" in log)
    }

    @Test
    fun `a failing Redis connection is told apart from a failing feature`() {
        val cause = IllegalStateException("down")
        redisFailure = cause
        val failure = assertThrows<ClientStartup.RedisConnectFailure> {
            runBlocking { startup().load(listOf("core")) { it } }
        }
        assertSame(cause, failure.cause)
    }
}
