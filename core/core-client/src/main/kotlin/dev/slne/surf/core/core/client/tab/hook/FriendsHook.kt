package dev.slne.surf.core.core.client.tab.hook

import dev.slne.surf.core.api.friends.SurfFriendsApi
import dev.slne.surf.core.api.settings.SurfSettingsApi
import dev.slne.surf.core.api.settings.setting.FriendHighlightStyle
import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.client.friends.FriendsClient
import dev.slne.surf.core.core.client.friends.redis.event.FriendsAction
import dev.slne.surf.core.core.client.friends.redis.event.FriendsRedisEvent
import dev.slne.surf.core.core.client.settings.service.FriendHighlightSettings
import dev.slne.surf.core.core.client.settings.service.SettingsService
import dev.slne.surf.core.core.client.tab.service.TablistService
import dev.slne.surf.redis.event.OnRedisEvent
import java.util.*

/**
 * Highlights the names of a player's friends in that player's tab list in the style chosen with
 * [SettingKeys.FRIEND_HIGHLIGHT_STYLE].
 */
object FriendsHook {

    /**
     * How the player identified by [viewerUuid] sees [targetUuid]: in the viewer's highlight style
     * if they are friends, [FriendHighlightStyle.NONE] otherwise or when the viewer turned the
     * highlighting off. Always [FriendHighlightStyle.NONE] when the friends feature does not run on
     * this server.
     */
    fun highlightStyle(viewerUuid: UUID, targetUuid: UUID): FriendHighlightStyle {
        if (viewerUuid == targetUuid || !FriendsClient.isLoaded) return FriendHighlightStyle.NONE

        val style = chosenStyle(viewerUuid)
        if (style == FriendHighlightStyle.NONE || !SurfFriendsApi.hasFriendship(viewerUuid, targetUuid)) {
            return FriendHighlightStyle.NONE
        }

        return style
    }

    /**
     * The highlight style of [viewerUuid], also honouring the legacy boolean an older server may
     * have saved (see [FriendHighlightSettings.effectiveStyle]).
     */
    @Suppress("DEPRECATION")
    private fun chosenStyle(viewerUuid: UUID): FriendHighlightStyle = FriendHighlightSettings.effectiveStyle(
        SurfSettingsApi.getSettingValue(viewerUuid, SettingKeys.FRIEND_HIGHLIGHT_STYLE),
        SurfSettingsApi.getSettingValue(viewerUuid, SettingKeys.FRIEND_HIGHLIGHT_BOLD),
    )

    /**
     * Refreshes a viewer's tab list when they change the setting (or an older server changes the
     * legacy boolean). Friendship changes arrive through [onFriendsEvent], which must be subscribed
     * to the Redis connection separately.
     */
    fun createListeners() {
        SettingsService.onPlayerSettingsChanged { playerUuid, settingNames ->
            if (settingNames.any { it in FriendHighlightSettings.settingNames }) {
                TablistService.refreshFriendHighlights(playerUuid)
            }
        }
    }

    @OnRedisEvent
    fun onFriendsEvent(event: FriendsRedisEvent) {
        if (event.action != FriendsAction.REQUEST_ACCEPTED && event.action != FriendsAction.FRIENDSHIP_REMOVED) {
            return
        }

        TablistService.refreshFriendHighlights(event.executorUuid)
        TablistService.refreshFriendHighlights(event.targetUuid)
    }
}
