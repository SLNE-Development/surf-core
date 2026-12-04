package dev.slne.surf.core.core.client.contentcreator.service

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.api.core.util.mutableObjectSetOf
import dev.slne.surf.api.core.util.toObjectSet
import dev.slne.surf.core.api.connection.SurfConnectionApi
import dev.slne.surf.core.api.connection.impl.TwitchConnection
import dev.slne.surf.core.api.contentcreator.ContentCreator
import dev.slne.surf.core.api.contentcreator.StreamingPlatform
import dev.slne.surf.core.api.contentcreator.listener.StateChangeListener
import dev.slne.surf.core.api.contentcreator.platform.PlatformState
import dev.slne.surf.core.api.contentcreator.platform.PlatformType
import dev.slne.surf.core.core.client.contentcreator.CoreContentCreator
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet

object ContentCreatorService {

    private val log = logger()

    private val stateChangeListeners = CopyOnWriteArraySet<StateChangeListener>()

    private val coreCreators = ConcurrentHashMap<UUID, CoreContentCreator>()
    private val onlineSessions = ConcurrentHashMap.newKeySet<UUID>()

    val contentCreators get() = coreCreators.values.toObjectSet<ContentCreator>()

    /**
     * Marks the session of [playerUuid] as active. Must be called on the connection thread before
     * the asynchronous [cacheCreator] is started, so that [endSession] can always cancel it out.
     */
    fun beginSession(playerUuid: UUID) {
        onlineSessions.add(playerUuid)
    }

    /**
     * Ends the session of [playerUuid] and returns the creator that was cached for it, if any, so
     * that the caller can still clean up platform listeners for a player that is already gone.
     */
    fun endSession(playerUuid: UUID): CoreContentCreator? {
        onlineSessions.remove(playerUuid)
        return coreCreators.remove(playerUuid)
    }

    /**
     * Reads the Twitch link of [playerUuid] (`public.account`, through the microservice) and caches
     * them as a content creator if they have one.
     *
     * Links are read when a player joins a server and are then kept for their session: a link made on
     * the website while the player is online is picked up on their next server join, or at once by
     * `/surfcore contentcreator debug`, which reads it again for a player not cached yet.
     */
    suspend fun cacheCreator(playerUuid: UUID) {
        cacheCreator(playerUuid, SurfConnectionApi.findTwitchConnection(playerUuid))
    }

    /** Caches [playerUuid] as the creator behind [connection], unless their session already ended. */
    internal fun cacheCreator(playerUuid: UUID, connection: TwitchConnection?) {
        connection ?: return

        val creator = CoreContentCreator(playerUuid).also { c ->
            c.twitchId = connection.twitchId.toString()
            c.twitchName = connection.twitchName
        }

        coreCreators[playerUuid] = creator

        if (playerUuid !in onlineSessions) {
            coreCreators.remove(playerUuid, creator)
        }
    }

    /**
     * Forces the state of the [platformType] platform of the content creator behind [playerUuid] to
     * [newState] and notifies every registered state change listener.
     *
     * @return `false` if that player is no known content creator or has no such platform
     */
    fun updatePlatformState(
        playerUuid: UUID,
        platformType: PlatformType,
        newState: PlatformState
    ): Boolean {
        val platform = getContentCreator(playerUuid)?.getStreamingPlatform(platformType) ?: return false

        platform.state = newState
        callOnStateChangeListener(playerUuid, platform, newState)

        return true
    }

    fun registerStateChangeListener(listener: StateChangeListener) {
        stateChangeListeners.add(listener)
    }

    /** Removes a listener added with [registerStateChangeListener]; returns whether it was registered. */
    fun unregisterStateChangeListener(listener: StateChangeListener): Boolean =
        stateChangeListeners.remove(listener)

    /** The cached creator whose Twitch account has the user id [twitchId], or `null`. */
    fun findByTwitchId(twitchId: String): CoreContentCreator? =
        coreCreators.values.firstOrNull { it.twitchId == twitchId }

    /**
     * Notifies every registered [StateChangeListener] that [streamingPlatform] of [playerUuid]
     * changed to [newState]. A listener that throws does not stop the others.
     */
    fun callOnStateChangeListener(
        playerUuid: UUID,
        streamingPlatform: StreamingPlatform,
        newState: PlatformState
    ) {
        for (listener in stateChangeListeners) {
            try {
                listener.onStateChanged(playerUuid, streamingPlatform, newState)
            } catch (e: Exception) {
                log.atWarning()
                    .withCause(e)
                    .log(
                        "State change listener ${listener.javaClass.name} threw while handling " +
                                "$newState for $playerUuid."
                    )
            }
        }
    }

    /**
     * Drops all cached player state.
     */
    fun clear() {
        onlineSessions.clear()
        coreCreators.clear()
    }

    /**
     * Whether the session of [playerUuid] is still active.
     */
    fun isSessionActive(playerUuid: UUID): Boolean = playerUuid in onlineSessions

    fun getContentCreator(uuid: UUID): ContentCreator? = coreCreators[uuid]

    /**
     * Returns the creator whose [platformType] platform is named [platformName], or `null` if no
     * cached creator matches.
     */
    fun findByPlatformName(platformType: PlatformType, platformName: String): ContentCreator? {
        for (creator in coreCreators.values) {
            val platform = creator.getStreamingPlatform(platformType) ?: continue
            if (platform.name.equals(platformName, ignoreCase = true)) {
                return creator
            }
        }

        return null
    }

    fun getContentCreators(uuids: ObjectSet<UUID>): ObjectSet<ContentCreator> = uuids.mapNotNullTo(
        mutableObjectSetOf()
    ) { getContentCreator(it) }
}
