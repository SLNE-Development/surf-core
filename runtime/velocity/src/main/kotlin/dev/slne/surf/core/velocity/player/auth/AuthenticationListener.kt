@file:Suppress("UnstableApiUsage")

package dev.slne.surf.core.velocity.player.auth

import com.github.shynixn.mccoroutine.velocity.launch
import com.velocitypowered.api.event.Continuation
import com.velocitypowered.api.event.ResultedEvent
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.connection.DisconnectEvent
import com.velocitypowered.api.event.connection.LoginEvent
import com.velocitypowered.api.event.connection.PostLoginEvent
import com.velocitypowered.api.event.connection.PreTransferEvent
import com.velocitypowered.api.event.player.CookieReceiveEvent
import com.velocitypowered.api.event.player.PlayerChooseInitialServerEvent
import com.velocitypowered.api.network.HandshakeIntent
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.api.core.util.random
import dev.slne.surf.core.core.client.connection.ConnectionKickMessages
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.velocity.core.velocityCoreSettings
import dev.slne.surf.core.velocity.plugin
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.jvm.optionals.getOrNull
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

/**
 * Login checks of this proxy: the login domain, and the token of a transfer from another proxy
 * ([AuthenticationService]).
 */
object AuthenticationListener {
    private val log = logger()

    /** How long the proxy waits for the client to answer the cookie request of a transfer login. */
    private val COOKIE_TIMEOUT = 5.seconds

    /** Players whose transfer from another proxy was verified; consumed when their session opens. */
    val transfers: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

    private val pendingTransfers = ConcurrentHashMap<UUID, PendingTransfer>()
    private val bypassWarnings: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

    /** A transfer login waiting for the client's cookie. Finished exactly once. */
    private class PendingTransfer(val event: LoginEvent, val continuation: Continuation) {
        private val finished = AtomicBoolean()

        fun finish(outcome: AuthenticationService.Outcome) {
            if (!finished.compareAndSet(false, true)) return

            val player = event.player
            if (outcome == AuthenticationService.Outcome.VERIFIED) {
                transfers.add(player.uniqueId)
            } else {
                log.atInfo().log("Refused the transfer login of %s: %s", player.username, outcome)
                event.result = ResultedEvent.ComponentResult.denied(
                    ConnectionKickMessages.transferNotVerified(player.language())
                )
            }
            continuation.resume()
        }
    }

    @Subscribe
    fun onLogin(event: LoginEvent, continuation: Continuation) {
        val player = event.player
        if (player.handshakeIntent != HandshakeIntent.TRANSFER) {
            try {
                checkDomain(event)
            } finally {
                continuation.resume()
            }
            return
        }

        val uuid = player.uniqueId
        val pending = PendingTransfer(event, continuation)
        pendingTransfers.put(uuid, pending)?.finish(AuthenticationService.Outcome.TIMEOUT)

        plugin.container.launch {
            delay(COOKIE_TIMEOUT)
            if (pendingTransfers.remove(uuid, pending)) {
                pending.finish(AuthenticationService.Outcome.TIMEOUT)
            }
        }

        player.requestCookie(AuthenticationService.key)
    }

    /** Refuses logins through a blocked domain (the result is set before the handler resumes). */
    private fun checkDomain(event: LoginEvent) {
        val player = event.player
        val settings = velocityCoreSettings
        val decision = DomainAccess.decide(
            domain = player.virtualHost.getOrNull()?.hostString,
            teamDomain = settings.teamDomain,
            blockedDomains = settings.blockedDomains,
            hasTeamAccess = { player.hasPermission(CorePermissions.Player.TEAM_DOMAIN) },
            hasBypass = { player.hasPermission(CorePermissions.Player.BYPASS_BLOCKED_DOMAIN) },
        )

        when (decision) {
            DomainAccess.Decision.ALLOW -> Unit
            // The client cannot show chat messages during the login; told after it.
            DomainAccess.Decision.ALLOW_WITH_WARNING -> bypassWarnings.add(player.uniqueId)
            DomainAccess.Decision.DENY -> event.result = ResultedEvent.ComponentResult.denied(
                ConnectionKickMessages.unofficialDomain(player.language())
            )
        }
    }

    @Subscribe
    suspend fun onCookieReceive(event: CookieReceiveEvent) {
        if (event.originalKey != AuthenticationService.key) return

        val uuid = event.player.uniqueId
        val pending = pendingTransfers[uuid] ?: return
        val outcome = AuthenticationService.authenticate(uuid, event.originalData)

        if (pendingTransfers.remove(uuid, pending)) {
            pending.finish(outcome)
        }
    }

    @Subscribe
    fun onPostLogin(event: PostLoginEvent) {
        if (bypassWarnings.remove(event.player.uniqueId)) {
            event.player.sendTranslated("connection.domain.bypass-warning")
        }
    }

    @Subscribe
    fun onDisconnect(event: DisconnectEvent) {
        val uuid = event.player.uniqueId
        pendingTransfers.remove(uuid)?.finish(AuthenticationService.Outcome.TIMEOUT)
        // A login that never opened a session must not mark the next one as transferred.
        transfers.remove(uuid)
        bypassWarnings.remove(uuid)
    }

    @Subscribe
    suspend fun onInitialServer(event: PlayerChooseInitialServerEvent) {
        val player = event.player

        if (player.handshakeIntent != HandshakeIntent.TRANSFER) {
            return
        }

        val lastServerName = AuthenticationService.consumeLastServer(player.uniqueId) ?: return

        plugin.proxy.getServer(lastServerName)
            .ifPresent(event::setInitialServer)
    }

    @Subscribe
    suspend fun onPreTransfer(event: PreTransferEvent) {
        val player = event.player()
        val token = generateToken()

        AuthenticationService.preTransfer(player.uniqueId, token)

        player.currentServer
            .getOrNull()
            ?.serverInfo
            ?.name
            ?.let { serverName -> AuthenticationService.rememberLastServer(player.uniqueId, serverName) }

        player.storeCookie(
            AuthenticationService.key,
            token,
        )
    }

    private fun generateToken(): ByteArray {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return bytes
    }
}

/** Which login domains are allowed; host names compare case-insensitively. */
object DomainAccess {
    enum class Decision { ALLOW, ALLOW_WITH_WARNING, DENY }

    fun decide(
        domain: String?,
        teamDomain: String,
        blockedDomains: Collection<String>,
        hasTeamAccess: () -> Boolean,
        hasBypass: () -> Boolean,
    ): Decision {
        val host = domain?.trimEnd('.')?.lowercase(Locale.ROOT) ?: return Decision.ALLOW
        val isTeamDomain = host == teamDomain.lowercase(Locale.ROOT)

        if (isTeamDomain && hasTeamAccess()) return Decision.ALLOW

        val isBlocked = isTeamDomain || blockedDomains.any { it.equals(host, ignoreCase = true) }
        if (!isBlocked) return Decision.ALLOW

        return if (hasBypass()) Decision.ALLOW_WITH_WARNING else Decision.DENY
    }
}
