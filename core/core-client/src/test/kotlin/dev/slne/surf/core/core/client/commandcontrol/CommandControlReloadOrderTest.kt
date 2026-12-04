package dev.slne.surf.core.core.client.commandcontrol

import dev.slne.surf.core.core.common.commandcontrol.CommandGroup
import dev.slne.surf.core.core.common.commandcontrol.rpc.CommandControlRpcService
import dev.slne.surf.core.core.common.commandcontrol.rpc.LegacyCommandGroup
import dev.slne.surf.core.core.common.commandcontrol.rpc.LegacyMigrationResult
import dev.slne.surf.core.core.common.config.ConfigIdentity
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** Two changes in quick succession: the groups loaded last are the ones applied last. */
class CommandControlReloadOrderTest {
    private fun groups(vararg commands: String) = listOf(CommandGroup("global", "test", "", commands.toList()))

    /** Answers the start with nothing, then the first reload slowly with A, the second at once with B. */
    private class SlowFirstReload : CommandControlRpcService {
        val calls = AtomicInteger()
        val releaseFirst = CompletableDeferred<Unit>()
        val firstStarted = CompletableDeferred<Unit>()

        override suspend fun groupsFor(server: String, category: String): List<CommandGroup> =
            when (calls.incrementAndGet()) {
                1 -> emptyList()
                2 -> {
                    firstStarted.complete(Unit)
                    releaseFirst.await()
                    listOf(CommandGroup("global", "test", "", listOf("a")))
                }

                else -> listOf(CommandGroup("global", "test", "", listOf("b")))
            }

        override suspend fun allGroups() = emptyList<CommandGroup>()
        override suspend fun setGroup(scope: String, name: String, permission: String, commands: List<String>, author: String) =
            throw UnsupportedOperationException()

        override suspend fun deleteGroup(scope: String, name: String, author: String) = false
        override suspend fun migrateLegacy(server: String, groups: List<LegacyCommandGroup>): LegacyMigrationResult =
            throw UnsupportedOperationException()

        override suspend fun announceReload(author: String) = Unit
    }

    @AfterEach
    fun tearDown() {
        CommandControlStore.stop()
        CommandControlStore.rpcOverride = null
    }

    @Test
    fun `a slow older reload does not overwrite a newer one`(@TempDir data: Path) = runBlocking {
        val service = SlowFirstReload()
        CommandControlStore.rpcOverride = service
        CommandControlStore.start(ConfigIdentity("event01", "event"), data)

        val first = async(Dispatchers.IO) { CommandControlStore.reload() }
        service.firstStarted.await()
        val second = async(Dispatchers.IO) { CommandControlStore.reload() }
        delay(200) // the second change arrives while the first is still loading
        service.releaseFirst.complete(Unit)
        first.await()
        second.await()

        assertEquals(groups("b"), CommandControlStore.groups.map { it.copy(updatedAt = 0) })
    }
}
