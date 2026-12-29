package dev.slne.surf.core.minestom.essentials

import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.SurfCoreMinestomPlugin
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import dev.slne.surf.core.minestom.command.anyExecutorSuspend
import dev.slne.surf.core.minestom.command.registerAdminShortcuts
import dev.slne.surf.core.minestom.essentials.command.attributeCommand
import dev.slne.surf.core.minestom.essentials.command.clearCommand
import dev.slne.surf.core.minestom.essentials.command.configureFillstack
import dev.slne.surf.core.minestom.essentials.command.configureFly
import dev.slne.surf.core.minestom.essentials.command.configureGod
import dev.slne.surf.core.minestom.essentials.command.configureHeal
import dev.slne.surf.core.minestom.essentials.command.configureHurt
import dev.slne.surf.core.minestom.essentials.command.configureItemEdit
import dev.slne.surf.core.minestom.essentials.command.configureKnight
import dev.slne.surf.core.minestom.essentials.command.configureMakeSpecial
import dev.slne.surf.core.minestom.essentials.command.configureRepair
import dev.slne.surf.core.minestom.essentials.command.configureRestart
import dev.slne.surf.core.minestom.essentials.command.configureSkin
import dev.slne.surf.core.minestom.essentials.command.configureSpeed
import dev.slne.surf.core.minestom.essentials.command.configureStrike
import dev.slne.surf.core.minestom.essentials.command.configureTeleportRandom
import dev.slne.surf.core.minestom.essentials.command.configureTestSound
import dev.slne.surf.core.minestom.essentials.command.configureTool
import dev.slne.surf.core.minestom.essentials.command.configureTop
import dev.slne.surf.core.minestom.essentials.command.damageCommand
import dev.slne.surf.core.minestom.essentials.command.effectCommand
import dev.slne.surf.core.minestom.essentials.command.enchantmentCommand
import dev.slne.surf.core.minestom.essentials.command.experienceCommand
import dev.slne.surf.core.minestom.essentials.command.gameModeCommand
import dev.slne.surf.core.minestom.essentials.command.giveCommand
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
import dev.slne.surf.core.minestom.essentials.config.initEssentialsConfig
import dev.slne.surf.core.minestom.essentials.config.reloadEssentialsConfig
import dev.slne.surf.core.minestom.essentials.listener.EssentialsListener
import kotlin.system.measureTimeMillis
import net.minestom.server.entity.Player

/**
 * The former surf-essentials on Minestom: the commands that make sense without vanilla world
 * mechanics (docs/essentials-permissions.md §2). Player commands and the vanilla-named commands
 * are top level; staff tools are actions of `/surfcore essentials` and also top-level commands
 * under their former surf-essentials labels ([registerShortcuts]). Broadcast, info and maxplayers
 * are network-wide and belong to the network commands.
 */
object EssentialsMinestomFeature : MinestomFeature {
    override val id = "essentials"
    override val switchable = true
    override val enabledByDefault = true

    override suspend fun onLoad() {
        initEssentialsConfig(dataDirectory)
    }

    override suspend fun onEnable() {
        EssentialsListener.register(SurfCoreMinestomPlugin.eventNode)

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

        registerShortcuts()
    }

    /**
     * The top-level forms of the staff tools ([registerAdminShortcuts]). `/restart` has its own
     * tree ([restartShortcut]): its `#cancel` branch next to arguments is not a linear command.
     * `reload` only reads this feature's config, which a top-level `/reload` would not suggest.
     */
    internal fun registerShortcuts() {
        restartShortcut()
        registerAdminShortcuts(adminSubtrees(), skip = setOf("restart", "reload"))
    }

    override fun onPlayerQuit(player: Player) = EssentialsListener.onQuit(player)

    override fun adminActions() = listOf(
        MinestomAdminAction("fly", CorePermissions.Essentials.FLY_COMMAND, "essentials.admin.help.fly", "[player]") { configureFly() },
        MinestomAdminAction("heal", CorePermissions.Essentials.HEAL_COMMAND, "essentials.admin.help.heal", "[player]") { configureHeal() },
        MinestomAdminAction("god", CorePermissions.Essentials.GOD_COMMAND, "essentials.admin.help.god", "[player]") { configureGod() },
        MinestomAdminAction(
            "speed", CorePermissions.Essentials.SPEED_COMMAND, "essentials.admin.help.speed",
            "[both <speed> | walk|fly [speed] [player]]"
        ) { configureSpeed() },
        MinestomAdminAction("tpr", CorePermissions.Essentials.TELEPORT_RANDOM_COMMAND, "essentials.admin.help.tpr") {
            configureTeleportRandom()
        },
        MinestomAdminAction("top", CorePermissions.Essentials.TELEPORT_TOP_COMMAND, "essentials.admin.help.top", "[player]") {
            configureTop()
        },
        MinestomAdminAction("hurt", CorePermissions.Essentials.HURT_COMMAND, "essentials.admin.help.hurt", "<targets> <amount>") {
            configureHurt()
        },
        MinestomAdminAction("strike", CorePermissions.Essentials.STRIKE_COMMAND, "essentials.admin.help.strike", "<players>") {
            configureStrike()
        },
        MinestomAdminAction(
            "itemedit", CorePermissions.Essentials.ITEM_EDIT_COMMAND, "essentials.admin.help.itemedit",
            "<displayname|lore|enchant> …"
        ) { configureItemEdit() },
        MinestomAdminAction("tool", CorePermissions.Essentials.TOOL_COMMAND, "essentials.admin.help.tool", "<repair|upgrade|downgrade>") {
            configureTool()
        },
        MinestomAdminAction("testsound", CorePermissions.Essentials.TEST_SOUND_COMMAND, "essentials.admin.help.testsound", "<sound> [pitch] [volume]") {
            configureTestSound()
        },
        MinestomAdminAction("repair", CorePermissions.Essentials.REPAIR_COMMAND, "essentials.admin.help.repair", "[player]") {
            configureRepair()
        },
        MinestomAdminAction("fillstack", CorePermissions.Essentials.FILLSTACK_COMMAND, "essentials.admin.help.fillstack") {
            configureFillstack()
        },
        MinestomAdminAction("knight", CorePermissions.Essentials.KNIGHT_COMMAND, "essentials.admin.help.knight") { configureKnight() },
        MinestomAdminAction("makespecial", CorePermissions.Essentials.MAKE_SPECIAL_COMMAND, "essentials.admin.help.makespecial") {
            configureMakeSpecial()
        },
        MinestomAdminAction("skin", CorePermissions.Essentials.SKIN_CHANGE_COMMAND, "essentials.admin.help.skin", "<set <name> [player] | reset [player]>") {
            configureSkin()
        },
        MinestomAdminAction(
            "restart", CorePermissions.Essentials.RESTART_COMMAND, "essentials.admin.help.restart",
            "[cancel | schedule <delay> [reason]]"
        ) { configureRestart() },
        MinestomAdminAction("reload", CorePermissions.Essentials.CONFIG_RELOAD, "essentials.admin.help.reload") {
            anyExecutorSuspend { sender, _ ->
                var reloaded: Boolean
                val millis = measureTimeMillis { reloaded = reloadEssentialsConfig() }
                sender.sendMessage(
                    if (reloaded) CommandMessages.configReloaded(id, millis, sender.language())
                    else CommandMessages.configReloadFailed(id, language = sender.language())
                )
            }
        },
    )
}
