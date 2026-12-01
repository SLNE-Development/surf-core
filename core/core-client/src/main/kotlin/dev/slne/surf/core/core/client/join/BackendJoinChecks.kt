package dev.slne.surf.core.core.client.join

import dev.slne.surf.api.core.luckperms.LuckPermsAccess
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.common.monitoring.SurfMetrics
import dev.slne.surf.core.api.join.JoinAttempt
import dev.slne.surf.core.api.join.JoinDenial
import dev.slne.surf.core.api.join.JoinRequirements
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.join.BackendJoinCheck
import dev.slne.surf.redis.request.HandleRedisRequest
import dev.slne.surf.redis.request.RequestContext
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException

/**
 * A join attempt whose permissions come from LuckPerms, so it works before the player is online
 * (on a backend, the join check runs before the player exists there). [language] is the player's
 * language when the proxy sent it, otherwise refusals use [JoinAttempt.language]'s fallback.
 */
class LuckPermsJoinAttempt(
    override val uuid: UUID,
    override val name: String,
    override val server: String?,
    override val language: String? = null,
) : LocalizedJoinAttempt {
    override suspend fun hasPermission(permission: String): Boolean {
        val user = LuckPermsAccess.getUser(uuid) ?: LuckPermsAccess.loadUser(uuid)
        return user.cachedData.getPermissionData(user.queryOptions).checkPermission(permission).asBoolean()
    }
}

/**
 * The backend side of the proxy's join check, see [BackendJoinCheck]: answers the proxy's question
 * for this server and remembers whom it allowed, so the backend does not check them a second time
 * when they arrive ([consumeProxyCheck]).
 */
object BackendJoinChecks {
    private val log = logger()

    /** How long an allowed proxy check covers the player's arrival on this backend. */
    private val PROXY_CHECK_VALIDITY = 30.seconds

    private val proxyChecked = ConcurrentHashMap<UUID, Long>()

    /** Registers the request handler; call once from the backend's load phase, before Redis connects. */
    fun register() {
        SurfCoreClient.redisApi.registerRequestHandler(Handler)
    }

    /**
     * Whether the proxy checked [uuid] for this server within the last few seconds and allowed them.
     * Consumes that check: the next arrival is checked again.
     */
    fun consumeProxyCheck(uuid: UUID): Boolean {
        val checkedAt = proxyChecked.remove(uuid) ?: return false
        return System.currentTimeMillis() - checkedAt <= PROXY_CHECK_VALIDITY.inWholeMilliseconds
    }

    /**
     * Checks a player arriving on this backend, unless the proxy already did ([consumeProxyCheck]):
     * without a proxy in front (standalone), or when the proxy could not reach this server.
     */
    suspend fun checkArrival(uuid: UUID, name: String): JoinDenial? {
        if (consumeProxyCheck(uuid)) {
            return null
        }

        return JoinRequirements.check(LuckPermsJoinAttempt(uuid, name, SurfServer.current().name))
            ?.also { SurfMetrics.joinDenied(it.requirementId) }
    }

    private fun rememberProxyCheck(uuid: UUID) {
        val now = System.currentTimeMillis()
        proxyChecked[uuid] = now
        proxyChecked.values.removeIf { now - it > PROXY_CHECK_VALIDITY.inWholeMilliseconds }
    }

    /** Public, because surf-redis finds the handler method by reflection. */
    object Handler {
        @HandleRedisRequest
        suspend fun handle(context: RequestContext<BackendJoinCheck.Request>) {
            val request = context.request
            if (!request.server.equals(SurfServer.current().name, ignoreCase = true)) {
                return
            }

            val denial = try {
                JoinRequirements.check(
                    LuckPermsJoinAttempt(request.uuid, request.name, request.server, request.language)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.atSevere().withCause(e).log("Join check of %s for the proxy failed", request.name)
                return
            }

            if (denial == null) {
                rememberProxyCheck(request.uuid)
            }

            context.respond(BackendJoinCheck.Response(denial?.requirementId, denial?.reason))
        }
    }
}
