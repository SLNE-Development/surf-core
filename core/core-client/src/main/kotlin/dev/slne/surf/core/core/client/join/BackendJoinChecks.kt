package dev.slne.surf.core.core.client.join

import dev.slne.surf.api.core.luckperms.LuckPermsAccess
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.monitoring.metrics.SurfMetrics
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.join.JoinAttempt
import dev.slne.surf.core.api.join.JoinDenial
import dev.slne.surf.core.api.join.JoinRequirements
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.feature.FeatureDisabledException
import dev.slne.surf.core.core.common.join.BackendJoinCheck
import dev.slne.surf.redis.RedisApi
import dev.slne.surf.redis.request.HandleRedisRequest
import dev.slne.surf.redis.request.RequestContext
import java.util.*
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
 * for this server and reserves a place for whom it allowed ([ArrivalReservations]), so the
 * `max-players` gate counts them before they arrive and the backend does not check them a second
 * time when they do ([consumeProxyCheck]).
 *
 * The handler runs on every surf-core server, also where the feature `join` is off: there it
 * answers "allowed" at once instead of letting the proxy wait for its timeout.
 */
object BackendJoinChecks {
    private val log = logger()

    /** How long an allowed proxy check covers (and reserves a place for) the player's arrival. */
    private val PROXY_CHECK_VALIDITY = 10.seconds

    private val reservations = ArrivalReservations(PROXY_CHECK_VALIDITY)

    /** One proxy check at a time, so two players cannot both take the last place. */
    private val checkLock = Mutex()

    /** Registers the request handler; [SurfCoreClient.load] does, before Redis connects. */
    fun register(redisApi: RedisApi) {
        redisApi.registerRequestHandler(Handler)
    }

    /**
     * Whether the proxy checked [uuid] for this server within the last few seconds and allowed them.
     * Consumes that check: the next arrival is checked again.
     */
    fun consumeProxyCheck(uuid: UUID): Boolean = reservations.consume(uuid)

    /** Players the proxy may still send here that are not online yet (see [ArrivalReservations]). */
    fun pendingArrivals(): Int = reservations.pending()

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

    /** Public, because surf-redis finds the handler method by reflection. */
    object Handler {
        @HandleRedisRequest
        suspend fun handle(context: RequestContext<BackendJoinCheck.Request>) {
            val request = context.request
            // The name, not SurfServer.current(): proxies run this handler too and are no backend.
            if (!request.server.equals(SurfCoreApi.getCurrentServerName(), ignoreCase = true)) {
                return
            }

            val denial = checkLock.withLock {
                // A new check replaces an earlier approval, so the player does not count twice.
                reservations.release(request.uuid)
                val denial = try {
                    JoinRequirements.check(
                        LuckPermsJoinAttempt(request.uuid, request.name, request.server, request.language)
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (_: FeatureDisabledException) {
                    // `join` is off here: nobody checks the player on arrival either.
                    context.respond(BackendJoinCheck.Response(null, null))
                    return
                } catch (e: Exception) {
                    // Let the proxy go on at once; nothing is reserved, so the backend checks the
                    // player itself when they arrive (fail-closed there).
                    log.atSevere().withCause(e).log("Join check of %s for the proxy failed", request.name)
                    context.respond(BackendJoinCheck.Response(null, null))
                    return
                }

                if (denial == null) {
                    reservations.reserve(request.uuid)
                }
                denial
            }

            context.respond(BackendJoinCheck.Response(denial?.requirementId, denial?.reason))
        }
    }
}
