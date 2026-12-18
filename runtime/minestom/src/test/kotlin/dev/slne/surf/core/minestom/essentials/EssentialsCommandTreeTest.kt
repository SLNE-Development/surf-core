@file:OptIn(InternalSurfApi::class)

package dev.slne.surf.core.minestom.essentials

import dev.slne.surf.api.minestom.command.CommandAPI
import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.shared.api.util.InternalSurfApi
import dev.slne.surf.core.core.common.command.AdminShortcuts
import dev.slne.surf.core.minestom.command.RecordingCommandPlatform
import dev.slne.surf.core.minestom.essentials.command.attributeCommand
import dev.slne.surf.core.minestom.essentials.command.clearCommand
import dev.slne.surf.core.minestom.essentials.command.damageCommand
import dev.slne.surf.core.minestom.essentials.command.effectCommand
import dev.slne.surf.core.minestom.essentials.command.enchantmentCommand
import dev.slne.surf.core.minestom.essentials.command.experienceCommand
import dev.slne.surf.core.minestom.essentials.command.gameModeCommand
import dev.slne.surf.core.minestom.essentials.command.giveCommand
import dev.slne.surf.core.minestom.essentials.command.killCommand
import dev.slne.surf.core.minestom.essentials.command.listCommand
import dev.slne.surf.core.minestom.essentials.command.registerPlayerCommands
import dev.slne.surf.core.minestom.essentials.command.rideCommand
import dev.slne.surf.core.minestom.essentials.command.soundCommand
import dev.slne.surf.core.minestom.essentials.command.spectateCommand
import dev.slne.surf.core.minestom.essentials.command.stopCommand
import dev.slne.surf.core.minestom.essentials.command.summonCommand
import dev.slne.surf.core.minestom.essentials.command.teleportCommand
import dev.slne.surf.core.minestom.essentials.command.timeCommand
import dev.slne.surf.core.minestom.essentials.command.weatherCommand
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test

/**
 * Builds every essentials command through surf-api's validation (argument order, node names, merge
 * conflicts), which otherwise only runs when the server registers them.
 */
@EnvTest
class EssentialsCommandTreeTest {
    private val platform = RecordingCommandPlatform()
    private val registered get() = platform.registered

    @BeforeTest
    fun install() = CommandAPI.installPlatform(platform)

    @AfterTest
    fun uninstall() = CommandAPI.uninstallPlatform(platform)

    @Test
    fun `top level commands are valid`(@Suppress("UNUSED_PARAMETER") env: Env) {
        registerPlayerCommands()
        listCommand()
        gameModeCommand()
        teleportCommand()
        giveCommand()
        clearCommand()
        killCommand()
        effectCommand()
        timeCommand()
        weatherCommand()
        summonCommand()
        enchantmentCommand()
        experienceCommand()
        spectateCommand()
        stopCommand()
        rideCommand()
        attributeCommand()
        damageCommand()
        soundCommand()
        EssentialsMinestomFeature.registerShortcuts()

        // 25 commands plus the 17 top-level forms of /surfcore essentials (fly, god, teleportrandom, …)
        assertEquals(42, registered.size)
    }

    @Test
    fun `admin actions are valid`(@Suppress("UNUSED_PARAMETER") env: Env) {
        val actions = EssentialsMinestomFeature.adminActions()
        val command = CommandAPICommand("surfcore").withSubcommand(subcommand("essentials") {
            for (action in actions) {
                withSubcommand(subcommand(action.name) {
                    withPermission(action.permission)
                    action.configure(this)
                })
            }
        })

        assertTrue(command.toDefinition().paths.isNotEmpty())
    }

    @Test
    fun `a top-level form needs the node its commandcontrol group opens`(@Suppress("UNUSED_PARAMETER") env: Env) {
        for (action in EssentialsMinestomFeature.adminActions()) {
            val shortcut = AdminShortcuts.forAction(AdminShortcuts.ESSENTIALS, action.name) ?: continue
            assertEquals(shortcut.permission, action.permission, action.name)
        }
    }
}
