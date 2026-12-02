package dev.slne.surf.core.paper.profile.menu.own

import dev.slne.surf.api.paper.builder.displayName
import dev.slne.surf.api.paper.builder.lore
import dev.slne.surf.api.paper.inventory.framework.dsl.slot
import dev.slne.surf.api.paper.inventory.framework.dsl.withItem
import dev.slne.surf.api.paper.inventory.framework.modifyConfig
import dev.slne.surf.api.paper.inventory.framework.view.onFirstRender
import dev.slne.surf.api.paper.inventory.framework.view.onOpen
import dev.slne.surf.api.paper.inventory.framework.view.settings
import dev.slne.surf.api.paper.inventory.framework.view.surfView
import dev.slne.surf.core.api.paper.util.surfPlayer
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.profile.menu.own.OwnProfileMenuContent
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.profile.menu.friends.openFriendsMenu
import dev.slne.surf.core.paper.profile.menu.playClickSound
import dev.slne.surf.core.paper.settings.menu.openSettingsMenu
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.ResolvableProfile
import org.bukkit.inventory.ItemType

@Suppress("UnstableApiUsage")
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
            withItem(ItemType.PLAYER_HEAD) {
                displayName(OwnProfileMenuContent.headDisplayName(player.name))

                setData(
                    DataComponentTypes.PROFILE,
                    ResolvableProfile.resolvableProfile(player.playerProfile)
                )

                lore(*OwnProfileMenuContent.headLore(surfPlayer, language))
            }
        }

        slot(2, 3) {
            withItem(ItemType.POPPY) {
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
            withItem(ItemType.REPEATER) {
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
