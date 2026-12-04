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
import dev.slne.surf.core.core.client.connection.ConnectionKickMessages
import dev.slne.surf.core.core.common.join.BackendJoinCheck
import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.redis.RedisApi
import dev.slne.surf.redis.request.HandleRedisRequest
import dev.slne.surf.redis.request.RequestContext
import java.util.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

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

    private val answerer = ProxyCheckAnswerer(
        reservations,
        capacity = { MaxPlayersRequirement.registered?.takeIf { JoinRequirements.isRegistered(MaxPlayersRequirement.ID) } },
        deadline = ProxyJoinChecks.TIMEOUT,
    )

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

        return JoinRequirements.check(LuckPermsJoinAttempt(uuid, name, SurfCoreApi.currentServer().name))
            ?.also { SurfMetrics.joinDenied(it.requirementId) }
    }

    /** How long [checkArrivalBounded] waits for LuckPerms and the microservice. */
    val ARRIVAL_TIMEOUT = 10.seconds

    /**
     * [checkArrival], given up after [ARRIVAL_TIMEOUT] (PSE-23): the platforms call it blocking on
     * the player's login/configuration thread, which a hanging microservice must not hold forever.
     * A check that times out refuses the player (fail closed, like a failed session check) with
     * the data-load screen in [language].
     */
    suspend fun checkArrivalBounded(uuid: UUID, name: String, language: String): JoinDenial? {
        // Wrapped: a finished check that allows the player (null) must not look like a timeout.
        val checked = withTimeoutOrNull(ARRIVAL_TIMEOUT) { listOf(checkArrival(uuid, name)) }
        if (checked != null) return checked.single()

        return JoinDenial(
            "timeout",
            ConnectionKickMessages.dataLoadFailure(
                language,
                SurfErrorReporter.reportConnectionFailure(
                    player = uuid,
                    name = name,
                    staffMessage = "The join check did not finish within $ARRIVAL_TIMEOUT (LuckPerms or the microservice hanging?).",
                ),
            ),
        )
    }

    /** Public, because surf-redis finds the handler method by reflection. */
    object Handler {
        @HandleRedisRequest
        suspend fun handle(context: RequestContext<BackendJoinCheck.Request>) {
            val request = context.request
            // The name, not SurfCoreApi.currentServer(): proxies run this handler too and are no backend.
            if (!request.server.equals(SurfCoreApi.currentServerName(), ignoreCase = true)) {
                return
            }

            val denial = try {
                answerer.answer(LuckPermsJoinAttempt(request.uuid, request.name, request.server, request.language)) {
                    JoinRequirements.check(it)
                }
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

            context.respond(BackendJoinCheck.Response(denial?.requirementId, denial?.reason))
        }
    }
}

/**
 * Answers one proxy join check for this backend and reserves the place of an allowed player.
 *
 * The requirements ([check]) run without a lock, so a slow one (a LuckPerms load, the Discord bot)
 * does not hold up the checks of other players. Only the last step is atomic: the free places are
 * counted again and the place is reserved in one step ([ArrivalReservations.reserveIf]), so two
 * players allowed at the same time cannot both take the last place. The one who comes second is
 * refused as `max-players`, unless they may bypass it.
 *
 * A check that took [deadline] (the proxy's timeout) or longer reserves nothing: the proxy has let
 * the player through without an answer already, the backend checks them itself on arrival, and a
 * reservation would only hold a place for someone who is there already.
 */
internal class ProxyCheckAnswerer(
    private val reservations: ArrivalReservations,
    /** The `max-players` gate, `null` where none is registered (no limit to count). */
    private val capacity: () -> MaxPlayersRequirement?,
    private val deadline: Duration,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) {
    private val log = logger()

    suspend fun answer(attempt: JoinAttempt, check: suspend (JoinAttempt) -> JoinDenial?): JoinDenial? {
        val started = timeSource.markNow()
        // A new check replaces an earlier approval, so the player does not count twice.
        reservations.release(attempt.uuid)

        val denial = check(attempt)
        if (denial != null) {
            return denial
        }

        if (started.elapsedNow() >= deadline) {
            log.atWarning().log(
                "Join check of %s took longer than the proxy waits; nothing reserved, checked on arrival",
                attempt.name
            )
            return null
        }

        val gate = capacity()
        if (gate == null) {
            reservations.reserve(attempt.uuid)
            return null
        }
        if (reservations.reserveIf(attempt.uuid) { pending -> gate.hasRoom(pending) }) {
            return null
        }

        // Full by now; the permission is looked up outside the atomic step (it may load the user).
        if (gate.mayBypass(attempt)) {
            reservations.reserve(attempt.uuid)
            return null
        }

        return JoinDenial(MaxPlayersRequirement.ID, MaxPlayersRequirement.serverFull(attempt.language()))
    }
}
