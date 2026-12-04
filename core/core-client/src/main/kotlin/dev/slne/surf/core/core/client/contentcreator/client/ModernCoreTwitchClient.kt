package dev.slne.surf.core.core.client.contentcreator.client

import com.github.twitch4j.TwitchClient
import com.github.twitch4j.TwitchClientBuilder
import com.github.twitch4j.events.ChannelGoLiveEvent
import com.github.twitch4j.events.ChannelGoOfflineEvent
import com.github.twitch4j.helix.domain.Stream
import dev.slne.surf.core.api.contentcreator.ContentCreator
import dev.slne.surf.core.api.contentcreator.platform.PlatformState
import dev.slne.surf.core.api.contentcreator.platform.PlatformType
import dev.slne.surf.core.core.client.contentcreator.CoreContentCreator
import dev.slne.surf.core.core.client.contentcreator.config.TwitchConfig
import dev.slne.surf.core.core.client.contentcreator.service.ContentCreatorService
import it.unimi.dsi.fastutil.objects.ObjectSet
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.*

object ModernCoreTwitchClient : ContentClient(PlatformType.TWITCH) {
    private const val BATCH_SIZE = 100

    private const val REQUEST_PARALLELISM = 8

    private const val MAX_FETCH_ATTEMPTS = 3

    private const val RETRY_BASE_DELAY_MILLIS = 500L

    @Volatile
    private lateinit var twitchClient: TwitchClient

    override val ioDispatcher: CoroutineDispatcher =
        Dispatchers.IO.limitedParallelism(REQUEST_PARALLELISM)

    override val isConfigured: Boolean
        get() = TwitchConfig.clientId.isNotEmpty() && TwitchConfig.clientSecret.isNotEmpty()

    override suspend fun build(pluginScope: CoroutineScope) {
        if (!isConfigured) {
            log.atWarning().log(
                "Twitch credentials are missing; set %s and %s",
                TwitchConfig.CLIENT_ID_ENV,
                TwitchConfig.CLIENT_SECRET_ENV,
            )
            return
        }

        twitchClient = TwitchClientBuilder.builder()
            .withEnableHelix(true)
            .withClientId(TwitchConfig.clientId)
            .withClientSecret(TwitchConfig.clientSecret)
            .build()
    }

    override fun registerStateChangeListener() {
        with(twitchClient.eventManager) {
            onEvent(ChannelGoLiveEvent::class.java) { event ->
                handleChannelEvent("go live", event.channel.id, event.channel.name, PlatformState.ONLINE)
            }
            onEvent(ChannelGoOfflineEvent::class.java) { event ->
                handleChannelEvent("go offline", event.channel.id, event.channel.name, PlatformState.OFFLINE)
            }
        }
    }

    /** Applies a channel event to the creator with the channel's user id (by name for old links). */
    private fun handleChannelEvent(eventName: String, channelId: String?, channelName: String, state: PlatformState) {
        try {
            val creator = channelId?.let(ContentCreatorService::findByTwitchId)
            val platform = creator?.getStreamingPlatform(PlatformType.TWITCH)

            if (creator != null && platform != null) {
                applyState(creator, platform, state)
            } else if (state == PlatformState.ONLINE) {
                channelGoLive(channelName)
            } else {
                channelGoOffline(channelName)
            }
        } catch (e: Exception) {
            log.atWarning()
                .withCause(e)
                .log("Failed to handle $eventName event for channel: $channelName")
        }
    }

    private val ContentCreator.twitchId: String?
        get() = (this as? CoreContentCreator)?.twitchId

    override suspend fun enableStreamEventListener(contentCreator: ContentCreator) {
        withContext(ioDispatcher) {
            if (!ContentCreatorService.isSessionActive(contentCreator.minecraftUuid)) {
                return@withContext
            }

            updateStreamers(ObjectSet.of(contentCreator))
            enableChannel(contentCreator)

            if (!ContentCreatorService.isSessionActive(contentCreator.minecraftUuid)) {
                disableChannel(contentCreator)
            }
        }
    }

    override suspend fun enableStreamEventListener(contentCreators: ObjectSet<out ContentCreator>) {
        withContext(ioDispatcher) {
            updateStreamers(contentCreators)
            contentCreators.forEach { enableChannel(it) }
        }
    }

    /**
     * Lets twitch4j watch the channel of [contentCreator] for go-live and go-offline events, by
     * its user id (no request; the helper polls the watched channels).
     */
    private fun enableChannel(contentCreator: ContentCreator) {
        val channelName = contentCreator.getStreamingPlatform(PlatformType.TWITCH)?.name ?: return
        val channelId = contentCreator.twitchId

        if (channelId == null) {
            log.atWarning().log("No Twitch user id for channel %s; its live state is only refreshed periodically", channelName)
            return
        }

        twitchClient.clientHelper.enableStreamEventListener(channelId, channelName)
    }

    override suspend fun disableStreamEventListener(contentCreator: ContentCreator) {
        withContext(ioDispatcher) {
            disableChannel(contentCreator)
        }
    }

    private fun disableChannel(contentCreator: ContentCreator) {
        val channelId = contentCreator.twitchId ?: return
        twitchClient.clientHelper.disableStreamEventListenerForId(channelId)
    }

    /**
     * Looks the streams of [contentCreators] up by their Twitch user ids; creators without an id
     * (none come from the microservice, only hand-made ones) by their login name.
     */
    override suspend fun lookupStreams(contentCreators: ObjectSet<out ContentCreator>): StreamLookup {
        val namesById = LinkedHashMap<String, String>()
        val namesWithoutId = mutableListOf<String>()

        for (creator in contentCreators) {
            val name = creator.getStreamingPlatform(PlatformType.TWITCH)?.name ?: continue
            val id = creator.twitchId

            if (id != null) namesById[id] = name else namesWithoutId += name
        }

        val (validNames, invalidNames) = partitionTwitchNames(namesWithoutId)
        if (invalidNames.isNotEmpty()) {
            log.atWarning()
                .log("Skipping invalid Twitch names: $invalidNames")
        }

        if (namesById.isEmpty() && validNames.isEmpty()) {
            return StreamLookup.EMPTY
        }

        val requests = namesById.keys.chunked(BATCH_SIZE).map { TwitchQuery(userIds = it) } +
                validNames.chunked(BATCH_SIZE).map { TwitchQuery(logins = it) }

        val results = coroutineScope {
            requests.map { query -> async { query to fetchStreams(query) } }.awaitAll()
        }

        val streams = LinkedHashMap<String, Stream>()
        val checkedNames = HashSet<String>(namesById.size + validNames.size)

        for ((query, batchStreams) in results) {
            if (batchStreams == null) {
                continue
            }

            checkedNames += query.userIds.mapNotNull(namesById::get)
            checkedNames += query.logins

            for (stream in batchStreams) {
                val name = namesById[stream.userId] ?: stream.userLogin.lowercase()
                streams[name] = stream
            }
        }

        return StreamLookup(streams, checkedNames)
    }

    /** One Helix `getStreams` request, by user ids or by logins. */
    private data class TwitchQuery(val userIds: List<String> = emptyList(), val logins: List<String> = emptyList()) {
        val size get() = userIds.size + logins.size
    }

    private suspend fun fetchStreams(query: TwitchQuery): List<Stream>? {
        var retryDelayMillis = RETRY_BASE_DELAY_MILLIS

        repeat(MAX_FETCH_ATTEMPTS) { attempt ->
            try {
                return twitchClient.helix
                    .getStreams(
                        null, null, null, BATCH_SIZE, null, null,
                        query.userIds.ifEmpty { null },
                        query.logins.ifEmpty { null }
                    )
                    .execute()
                    .streams
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.atWarning()
                    .withCause(e)
                    .log(
                        "Failed to fetch twitch streams for ${query.size} channels " +
                                "(attempt ${attempt + 1}/$MAX_FETCH_ATTEMPTS)."
                    )

                if (attempt == MAX_FETCH_ATTEMPTS - 1) {
                    return null
                }

                delay(retryDelayMillis.milliseconds)
                retryDelayMillis *= 2
            }
        }

        return null
    }

    override fun close() {
        super.close()

        if (::twitchClient.isInitialized) {
            twitchClient.close()
        }
    }
}
