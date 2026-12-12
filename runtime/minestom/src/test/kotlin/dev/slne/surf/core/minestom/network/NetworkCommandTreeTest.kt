@file:OptIn(InternalSurfApi::class)

package dev.slne.surf.core.minestom.network

import dev.slne.surf.api.minestom.command.CommandAPI
import dev.slne.surf.api.shared.api.util.InternalSurfApi
import dev.slne.surf.core.core.common.command.AdminShortcuts
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import dev.slne.surf.core.minestom.command.RecordingCommandPlatform
import dev.slne.surf.core.minestom.command.registerAdminShortcuts
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test

/** The network commands as top-level shortcuts (`/nlist`, `/nsend`, …), see [RecordingCommandPlatform]. */
@EnvTest
class NetworkCommandTreeTest {
    private val platform = RecordingCommandPlatform()
    private val registered get() = platform.registered

    @BeforeTest
    fun install() = CommandAPI.installPlatform(platform)

    @AfterTest
    fun uninstall() = CommandAPI.uninstallPlatform(platform)

    private fun paths(label: String) = registered.single { it.name == label }.paths.size

    @Test
    fun `every network command is a valid top-level command with all its branches`(@Suppress("UNUSED_PARAMETER") env: Env) {
        registerAdminShortcuts(mapOf(AdminShortcuts.NETWORK to networkAdminActions()))

        assertEquals(
            listOf("nlist", "ninfo", "nsend", "nserver", "nmaxplayers", "lastseen", "nbroadcast", "ntp"),
            registered.map { it.name },
        )
        assertEquals(3, paths("ninfo"), "ninfo, ninfo player <player>, ninfo server <server>")
        assertEquals(4, paths("nsend"), "nsend player|server|all|current")
    }

    @Test
    fun `a shortcut that cannot be registered does not stop the others`(@Suppress("UNUSED_PARAMETER") env: Env) {
        val broken = MinestomAdminAction("send", CorePermissions.Network.COMMAND_NETWORK_SEND, "") {}
        val list = networkAdminActions().first { it.name == "list" }

        registerAdminShortcuts(mapOf(AdminShortcuts.NETWORK to listOf(broken, list)))

        assertEquals(listOf("nlist"), registered.map { it.name })
    }

    @Test
    fun `a top-level form needs the node its commandcontrol group opens`(@Suppress("UNUSED_PARAMETER") env: Env) {
        for (action in networkAdminActions()) {
            val shortcut = AdminShortcuts.forAction(AdminShortcuts.NETWORK, action.name) ?: continue
            assertEquals(shortcut.permission, action.permission, action.name)
        }
    }
}
