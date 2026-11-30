package dev.slne.surf.core.minestom.essentials

import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.SurfCoreMinestomPlugin
import dev.slne.surf.core.minestom.command.MinestomAdminAction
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
import dev.slne.surf.core.minestom.essentials.config.initEssentialsConfig
import dev.slne.surf.core.minestom.essentials.listener.EssentialsListener
import net.minestom.server.entity.Player

/**
 * The former surf-essentials on Minestom: the commands that make sense without vanilla world
 * mechanics (docs/essentials-permissions.md §2). Player commands and the vanilla-named commands
 * are top level, staff tools live below `/surfcore essentials` with the shortcuts `/fly`, `/heal`
 * and `/restart`. Broadcast, info and maxplayers are network-wide and belong to the network commands.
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

        flyShortcut()
        healShortcut()
        restartShortcut()
    }

    override fun onPlayerQuit(player: Player) = EssentialsListener.onQuit(player)

    override fun adminActions() = listOf(
        MinestomAdminAction("fly", CorePermissions.Essentials.FLY_COMMAND, "Schaltet das Fliegen um", "[player]") { configureFly() },
        MinestomAdminAction("heal", CorePermissions.Essentials.HEAL_COMMAND, "Heilt einen Spieler", "[player]") { configureHeal() },
        MinestomAdminAction("god", CorePermissions.Essentials.GOD_COMMAND, "Schaltet die Unverwundbarkeit um", "[player]") { configureGod() },
        MinestomAdminAction(
            "speed", CorePermissions.Essentials.SPEED_COMMAND, "Setzt die Geh- und Fluggeschwindigkeit",
            "[both <speed> | walk|fly [speed] [player]]"
        ) { configureSpeed() },
        MinestomAdminAction("tpr", CorePermissions.Essentials.TELEPORT_RANDOM_COMMAND, "Teleportiert dich zu einem zufälligen Spieler") {
            configureTeleportRandom()
        },
        MinestomAdminAction("top", CorePermissions.Essentials.TELEPORT_TOP_COMMAND, "Teleportiert auf den höchsten Block", "[player]") {
            configureTop()
        },
        MinestomAdminAction("hurt", CorePermissions.Essentials.HURT_COMMAND, "Fügt Entities Schaden zu", "<targets> <amount>") {
            configureHurt()
        },
        MinestomAdminAction("strike", CorePermissions.Essentials.STRIKE_COMMAND, "Lässt einen Blitz einschlagen", "<players>") {
            configureStrike()
        },
        MinestomAdminAction(
            "itemedit", CorePermissions.Essentials.ITEM_EDIT_COMMAND, "Bearbeitet das Item in der Hand",
            "<displayname|lore|enchant> …"
        ) { configureItemEdit() },
        MinestomAdminAction("tool", CorePermissions.Essentials.TOOL_COMMAND, "Repariert oder verändert ein Werkzeug", "<repair|upgrade|downgrade>") {
            configureTool()
        },
        MinestomAdminAction("testsound", CorePermissions.Essentials.TEST_SOUND_COMMAND, "Spielt einen Sound ab", "<sound> [pitch] [volume]") {
            configureTestSound()
        },
        MinestomAdminAction("repair", CorePermissions.Essentials.REPAIR_COMMAND, "Repariert das Item in der Hand", "[player]") {
            configureRepair()
        },
        MinestomAdminAction("fillstack", CorePermissions.Essentials.FILLSTACK_COMMAND, "Füllt den Stack in der Hand auf") {
            configureFillstack()
        },
        MinestomAdminAction("knight", CorePermissions.Essentials.KNIGHT_COMMAND, "Macht dich zum Ritter") { configureKnight() },
        MinestomAdminAction("makespecial", CorePermissions.Essentials.MAKE_SPECIAL_COMMAND, "Markiert das Item als Spezialitem") {
            configureMakeSpecial()
        },
        MinestomAdminAction("skin", CorePermissions.Essentials.SKIN_CHANGE_COMMAND, "Ändert einen Skin", "<set <name> [player] | reset [player]>") {
            configureSkin()
        },
        MinestomAdminAction(
            "restart", CorePermissions.Essentials.RESTART_COMMAND, "Startet den Server neu",
            "[cancel | schedule <delay> [reason]]"
        ) { configureRestart() },
    )
}
