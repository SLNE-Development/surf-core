package dev.slne.surf.core.core.client.join

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.join.JoinDenial
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.join.BackendJoinCheck
import dev.slne.surf.redis.request.RequestTimeoutException
import java.util.*
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException

/**
 * The proxy side of [BackendJoinCheck]: asks a backend whether a player may join it.
 */
object ProxyJoinChecks {
    private val log = logger()

    /**
     * How long the proxy waits for the backend; without an answer the player is let through. Above
     * the slowest requirement (`discord-link` gives the Discord bot 5 s), so a slow check is not
     * mistaken for a dead backend. Every surf-core backend answers, also with `join` off.
     */
    internal val TIMEOUT = 7.seconds

    /**
     * Asks the backend [server] to check the player. `null` when the backend allows them or does not
     * answer in time (it then checks the player itself when they arrive). A refusal is written in
     * [language], the player's language as this proxy knows it.
     */
    suspend fun askBackend(uuid: UUID, name: String, server: String, language: String? = null): JoinDenial? {
        val response = try {
            SurfCoreClient.redisApi.sendRequest<BackendJoinCheck.Response>(
                BackendJoinCheck.Request(uuid, name, server, language),
                TIMEOUT.inWholeMilliseconds,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: RequestTimeoutException) {
            log.atWarning().log(
                "Backend %s did not answer the join check of %s in time; it checks the player itself",
                server, name
            )
            return null
        } catch (e: Exception) {
            log.atWarning().withCause(e).log("Join check of %s on backend %s failed", name, server)
            return null
        }

        val reason = response.reason ?: return null
        return JoinDenial(response.requirementId ?: "unknown", reason)
    }
}
