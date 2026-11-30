package dev.slne.surf.core.paper.essentials

import dev.slne.surf.core.paper.essentials.command.*
import dev.slne.surf.core.paper.essentials.command.minecraft.*
import dev.slne.surf.core.paper.essentials.command.table.*

/**
 * The top-level commands of essentials: player commands, the vanilla overrides and the shortcuts
 * `/fly`, `/heal`, `/restart`. Team and admin tools are actions of `/surfcore essentials`, see
 * [essentialsAdminActions].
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

        // Shortcuts of /surfcore essentials
        flyCommand()
        healCommand()
        restartCommand()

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

        // Replaced by other sessions (network /broadcast, /info, /maxplayers)
        changeSlotCommand()
        broadcastCommand()
        infoCommand()
    }
}
