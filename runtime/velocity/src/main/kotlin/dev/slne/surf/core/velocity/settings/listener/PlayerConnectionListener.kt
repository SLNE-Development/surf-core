package dev.slne.surf.core.velocity.settings.listener

import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.connection.DisconnectEvent
import com.velocitypowered.api.event.connection.PostLoginEvent
import dev.slne.surf.core.core.client.settings.platform.SettingsPlatform
import dev.slne.surf.core.core.client.settings.service.SettingsService
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

object PlayerConnectionListener {
    /** How long the login waits for the settings before it continues without them. */
    private val LOGIN_WAIT = 3.seconds

    /**
     * Loads the settings of the player in the background (retried while they are online, see
     * [SettingsService.cacheJoinedPlayerSettings]) and lets the login wait for them at most
     * [LOGIN_WAIT], so a slow or unreachable microservice does not hold up every login on the
     * proxy for the whole RPC timeout.
     */
    @Subscribe
    suspend fun onPostLogin(event: PostLoginEvent) {
        val player = event.player
        val loaded = CompletableDeferred<Boolean>()

        SettingsPlatform.launchAsync {
            try {
                loaded.complete(SettingsService.cacheJoinedPlayerSettings(player.uniqueId) { player.isActive })
            } finally {
                loaded.complete(false)
            }
        }

        withTimeoutOrNull(LOGIN_WAIT) { loaded.await() }
    }

    @Subscribe
    fun onDisconnect(event: DisconnectEvent) {
        SettingsService.invalidatePlayerSettingsCache(event.player.uniqueId)
    }
}
