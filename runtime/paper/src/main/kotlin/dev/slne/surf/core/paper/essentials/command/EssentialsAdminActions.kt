package dev.slne.surf.core.paper.essentials.command

import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.essentials.PaperEssentialsFeature
import dev.slne.surf.core.paper.essentials.command.minecraft.restartAction

/**
 * The actions of `/surfcore essentials`: the team and admin tools of essentials. Each is also a
 * top-level command under its former surf-essentials label
 * ([dev.slne.surf.core.core.common.command.AdminShortcuts]).
 */
fun essentialsAdminActions(): List<PaperAdminAction> = buildList {
    add(flyAction())
    add(healAction())
    add(restartAction())
    add(godAction())
    add(speedAction())
    add(teleportRandomAction())
    add(topAction())
    add(teleportOfflineAction())
    add(gameModeOfflineAction())
    add(skinAction())
    add(hurtAction())
    add(strikeAction())
    add(itemEditAction())
    add(toolAction())
    add(spawnerAction())
    add(worldAction())
    add(serializeItemAction())
    add(testSoundAction())
    add(repairAction())
    add(fillStackAction())
    add(knightAction())

    if (!PaperEssentialsFeature.hasSurvivalPlugin()) {
        add(makeSpecialAction())
    }
}
