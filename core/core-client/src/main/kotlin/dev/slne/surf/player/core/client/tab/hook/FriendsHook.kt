package dev.slne.surf.player.core.client.tab.hook

import dev.slne.surf.player.api.friends.SurfFriendsApi
import dev.slne.surf.player.api.settings.SurfSettingsApi
import dev.slne.surf.player.api.settings.setting.SettingKeys
import dev.slne.surf.player.core.client.friends.redis.event.FriendsAction
import dev.slne.surf.player.core.client.friends.redis.event.FriendsRedisEvent
import dev.slne.surf.player.core.client.settings.service.SettingsService
import dev.slne.surf.player.core.client.tab.service.TablistService
import dev.slne.surf.redis.event.OnRedisEvent
import java.util.*

/**
 * Shows the names of a player's friends in bold in that player's tab list, unless they turned
 * [SettingKeys.FRIEND_HIGHLIGHT_BOLD] off.
 */
object FriendsHook {

    /**
     * Whether the player identified by [viewerUuid] sees [targetUuid] highlighted: they are friends
     * and the viewer has not turned the highlighting off.
     */
    fun highlights(viewerUuid: UUID, targetUuid: UUID): Boolean =
        viewerUuid != targetUuid
                && SurfSettingsApi.getSettingValue(viewerUuid, SettingKeys.FRIEND_HIGHLIGHT_BOLD)
                && SurfFriendsApi.hasFriendship(viewerUuid, targetUuid)

    /**
     * Refreshes a viewer's tab list when they toggle the setting. Friendship changes arrive through
     * [onFriendsEvent], which must be subscribed to the Redis connection separately.
     */
    fun createListeners() {
        SettingsService.onPlayerSettingsChanged { playerUuid, settingNames ->
            if (SettingKeys.FRIEND_HIGHLIGHT_BOLD.name in settingNames) {
                TablistService.refreshFriendHighlights(playerUuid, resetOthers = true)
            }
        }
    }

    @OnRedisEvent
    fun onFriendsEvent(event: FriendsRedisEvent) {
        if (event.action != FriendsAction.REQUEST_ACCEPTED && event.action != FriendsAction.FRIENDSHIP_REMOVED) {
            return
        }

        TablistService.refreshFriendHighlights(event.executorUuid, resetOthers = true)
        TablistService.refreshFriendHighlights(event.targetUuid, resetOthers = true)
    }
}
