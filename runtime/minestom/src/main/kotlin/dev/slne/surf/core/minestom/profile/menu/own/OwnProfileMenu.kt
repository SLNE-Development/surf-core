package dev.slne.surf.core.minestom.profile.menu.own

import dev.slne.surf.api.minestom.builder.ItemDsl
import dev.slne.surf.api.minestom.inventory.framework.dsl.slot
import dev.slne.surf.api.minestom.inventory.framework.dsl.withItem
import dev.slne.surf.api.minestom.inventory.framework.modifyConfig
import dev.slne.surf.api.minestom.inventory.framework.view.onFirstRender
import dev.slne.surf.api.minestom.inventory.framework.view.onOpen
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.api.minestom.inventory.framework.view.settings
import dev.slne.surf.api.minestom.inventory.framework.view.surfView
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.core.api.minestom.util.surfPlayer
import dev.slne.surf.core.core.client.profile.menu.own.OwnProfileMenuContent
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.profile.menu.friends.openFriendsMenu
import dev.slne.surf.core.minestom.profile.menu.playClickSound
import dev.slne.surf.core.minestom.settings.menu.openSettingsMenu
import net.minestom.server.component.DataComponents
import net.minestom.server.entity.Player
import net.minestom.server.item.Material
import net.minestom.server.item.component.TooltipDisplay
import net.minestom.server.network.player.ResolvableProfile

val ownProfileMenu = surfView("Dein Profil") { // German fallback, translated per viewer in onOpen
    settings {
        rows(3)
        cancelAllInteractions()
    }

    onOpen {
        val language = player.language()
        modifyConfig { title(OwnProfileMenuContent.title(language)) }
    }

    onFirstRender {
        val player = this.player
        val surfPlayer = player.surfPlayer
        val language = player.language()

        slot(2, 5) {
            withItem(Material.PLAYER_HEAD) {
                displayName(OwnProfileMenuContent.headDisplayName(player.username))
                headOf(player)
                lore(*OwnProfileMenuContent.headLore(surfPlayer, language))
            }
        }

        slot(2, 3) {
            withItem(Material.POPPY) {
                displayName(OwnProfileMenuContent.friendsDisplayName(language))
                lore(*OwnProfileMenuContent.friendsLore(language))
            }

            onClick { click ->
                if (!click.player.hasPermission(CorePermissions.Friends.COMMAND_LIST)) return@onClick

                click.playClickSound()
                click.player.openFriendsMenu()
            }
        }

        slot(2, 7) {
            withItem(Material.REPEATER) {
                displayName(OwnProfileMenuContent.settingsDisplayName(language))
                lore(*OwnProfileMenuContent.settingsLore(language))
            }

            onClick { click ->
                click.playClickSound()
                click.player.openSettingsMenu()
            }
        }
    }
}

private fun ItemDsl.headOf(player: Player) {
    val skin = player.skin ?: return

    builder.set(DataComponents.PROFILE, ResolvableProfile(skin))
    builder.set(
        DataComponents.TOOLTIP_DISPLAY,
        TooltipDisplay(false, setOf(DataComponents.PROFILE))
    )
}
