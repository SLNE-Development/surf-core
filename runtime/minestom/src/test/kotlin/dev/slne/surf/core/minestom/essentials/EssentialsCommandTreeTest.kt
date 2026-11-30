@file:OptIn(InternalSurfApi::class)

package dev.slne.surf.core.minestom.essentials

import dev.slne.surf.api.minestom.command.CommandAPI
import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.CommandDefinition
import dev.slne.surf.api.minestom.command.RegisteredCommand
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.minestom.command.internal.CommandAPIPlatform
import dev.slne.surf.api.shared.api.util.InternalSurfApi
import dev.slne.surf.core.minestom.essentials.command.attributeCommand
import dev.slne.surf.core.minestom.essentials.command.clearCommand
import dev.slne.surf.core.minestom.essentials.command.damageCommand
import dev.slne.surf.core.minestom.essentials.command.effectCommand
import dev.slne.surf.core.minestom.essentials.command.enchantmentCommand
import dev.slne.surf.core.minestom.essentials.command.experienceCommand
import dev.slne.surf.core.minestom.essentials.command.flyShortcut
import dev.slne.surf.core.minestom.essentials.command.gameModeCommand
import dev.slne.surf.core.minestom.essentials.command.giveCommand
import dev.slne.surf.core.minestom.essentials.command.healShortcut
import dev.slne.surf.core.minestom.essentials.command.killCommand
import dev.slne.surf.core.minestom.essentials.command.listCommand
import dev.slne.surf.core.minestom.essentials.command.registerPlayerCommands
import dev.slne.surf.core.minestom.essentials.command.restartShortcut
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
import net.minestom.server.command.CommandSender
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test

/**
 * Builds every essentials command through surf-api's validation (argument order, node names, merge
 * conflicts), which otherwise only runs when the server registers them.
 */
@EnvTest
class EssentialsCommandTreeTest {
    private val registered = mutableListOf<CommandDefinition>()

    private val platform = object : CommandAPIPlatform {
        override fun register(definition: CommandDefinition, namespace: String?): RegisteredCommand {
            registered += definition
            return RegisteredCommand(definition.name, definition.aliases, namespace)
        }

        override fun unregister(name: String) = false
        override fun execute(sender: CommandSender, input: String) = 0
    }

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
        flyShortcut()
        healShortcut()
        restartShortcut()

        assertEquals(28, registered.size)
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
}
