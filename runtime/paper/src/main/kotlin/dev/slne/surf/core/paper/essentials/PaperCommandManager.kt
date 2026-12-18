package dev.slne.surf.core.paper.essentials

import dev.slne.surf.core.paper.command.registerAdminShortcuts
import dev.slne.surf.core.paper.essentials.command.*
import dev.slne.surf.core.paper.essentials.command.minecraft.*
import dev.slne.surf.core.paper.essentials.command.table.*

/**
 * The top-level commands of essentials: player commands, the vanilla overrides and the team and
 * admin tools, which are the actions of `/surfcore essentials` ([essentialsAdminActions]) under
 * their former surf-essentials labels ([registerAdminShortcuts]).
 */
object PaperCommandManager {
    fun registerAll() {
        // Vanilla overrides
        advancementCommand()
        attributeCommand()
        opCommand()
        deopCommand()
        listCommand()
        clearCommand()
        gameModeCommand()
        giveCommand()
        teleportCommand()
        enchantmentCommand()
        whitelistCommand()
        damageCommand()
        summonCommand()
        setWorldSpawnCommand()
        setPlayerIdleTimeoutCommand()
        seedCommand()
        rideCommand()
        reloadCommand()
        killCommand()
        functionCommand()
        difficultyCommand()
        defaultGameModeCommand()
        effectCommand()
        spectateCommand()
        weatherCommand()
        soundCommand()
        stopCommand()
        experienceCommand()
        gameRuleCommand()
        executeCommandAdditions()
        timeCommand()

        // Team and admin tools: top-level forms of /surfcore essentials
        registerAdminShortcuts(PaperEssentialsFeature.adminSubtrees())

        // Player commands
        hatCommand()
        trashCommand()
        backCommand()
        spawnCommand()
        suicideCommand()
        anvilCommand()
        cartographyTableCommand()
        grindstoneCommand()
        loomCommand()
        smithingTableCommand()
        stoneCutterCommand()
        workbenchCommand()
        signCommand()
        renameCommand()
        pingCommand()
        echestCommand()

        // Local to this server; the network-wide variants are /surfcore network broadcast and info.
        broadcastCommand()
        infoCommand()
    }
}
