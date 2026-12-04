package dev.slne.surf.core.core.common.transfer

import com.github.benmanes.caffeine.cache.Caffeine
import com.github.benmanes.caffeine.cache.Scheduler
import com.sksamuel.aedile.core.expireAfterWrite
import dev.slne.surf.core.api.server.connection.SurfServerConnectResult
import java.util.*
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred

object PlayerServerConnectionResultWatcher {
    private val pendingRequests = Caffeine.newBuilder()
        .expireAfterWrite(10.minutes)
        .scheduler(Scheduler.systemScheduler()) // Make sure the eviction listener will be called
        .evictionListener<UUID, CompletableDeferred<SurfServerConnectResult>> { uuid, deferred, cause ->
            if (cause.wasEvicted() && deferred != null && !deferred.isCompleted) {
                deferred.complete(
                    SurfServerConnectResult(
                        SurfServerConnectResult.Status.UNKNOWN_ERROR,
                        null
                    )
                )
            }
        }
        .build<UUID, CompletableDeferred<SurfServerConnectResult>>()

    fun watch(requestId: UUID): Deferred<SurfServerConnectResult> {
        return pendingRequests.get(requestId) { CompletableDeferred() }
    }

    /** Drops the pending request [requestId] without completing it; its caller stopped waiting. */
    fun forget(requestId: UUID) {
        pendingRequests.invalidate(requestId)
    }

    fun complete(requestId: UUID, result: SurfServerConnectResult) {
        val deferred = pendingRequests.asMap().remove(requestId)
        deferred?.complete(result)
    }
}