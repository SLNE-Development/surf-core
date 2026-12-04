package dev.slne.surf.core.core.client.chat.service

import com.github.benmanes.caffeine.cache.Caffeine
import dev.slne.surf.core.api.chat.entry.IgnoreListEntry
import dev.slne.surf.core.core.client.chat.platform.ChatPlatform
import dev.slne.surf.core.core.client.chat.rpc.chatIgnoreRpcService
import dev.slne.surf.core.core.client.friends.FriendsClient
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.api.core.util.logger
import java.time.OffsetDateTime
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The ignore lists of the players on this server.
 *
 * A list is loaded while the player connects ([loadOnConnect]); if that fails it is loaded again in
 * the background, and a player on this server without a loaded list gets it loaded on the first
 * check ([isIgnored]). Until then the player is treated as ignoring nobody.
 */
object IgnoreService {
    private val log = logger()

    /** How long a connecting player waits for their ignore list at most. */
    private val connectTimeout = 3.seconds
    private val retryDelay = 5.seconds
    private const val RETRIES = 5

    private val cache = Caffeine.newBuilder()
        .maximumSize(10_000)
        .build<UUID, List<IgnoreListEntry>>()

    /** The players whose list is being loaded in the background. */
    private val reloading = ConcurrentHashMap.newKeySet<UUID>()

    suspend fun ignore(uuid: UUID, ignoredUUID: UUID): Boolean {
        val ignored = chatIgnoreRpcService.createIgnore(uuid, ignoredUUID)
        if (ignored) {
            val updated = cache.asMap().computeIfPresent(uuid) { _, ignoreList ->
                ignoreList + IgnoreListEntry(uuid, ignoredUUID, OffsetDateTime.now())
            }

            // No list loaded yet: a one-entry list would hide the rest of it, load the whole list.
            if (updated == null && !tryLoad(uuid, connectTimeout)) {
                reloadInBackground(uuid)
            }

            // The microservice already deleted these requests while storing the ignore. Without the
            // friends feature this server keeps no friend requests.
            if (FriendsClient.isLoaded) {
                FriendsClient.removeFriendRequestsBetween(uuid, ignoredUUID)
            }
        }

        return ignored
    }

    suspend fun unignore(uuid: UUID, ignoredUUID: UUID): Boolean {
        val unignored = chatIgnoreRpcService.deleteIgnore(uuid, ignoredUUID)
        if (unignored) {
            cache.asMap().compute(uuid) { _, ignoreList ->
                ignoreList?.filterNot { it.target == ignoredUUID }
            }
        }

        return unignored
    }

    fun isIgnored(uuid: UUID, ignoredUUID: UUID): Boolean {
        val entries = cache.getIfPresent(uuid)

        if (entries == null) {
            if (ChatPlatform.isOnline(uuid)) {
                reloadInBackground(uuid)
            }
            return false
        }

        for (index in entries.indices) {
            if (entries[index].target == ignoredUUID) {
                return true
            }
        }

        return false
    }

    /**
     * Whether a message from [sender], who must be on this server, is kept from [receiver]
     * because [receiver] ignores them, see [IgnoreRules.blocksMessage].
     */
    fun blocksMessage(receiver: UUID, sender: UUID): Boolean =
        IgnoreRules.blocksMessage(isIgnored(receiver, sender)) {
            ChatPlatform.hasPermission(sender, CorePermissions.Chat.IGNORE_EXEMPT)
        }

    fun getCachedIgnoreList(uuid: UUID): List<IgnoreListEntry> {
        return cache.getIfPresent(uuid) ?: emptyList()
    }

    /** Loads the ignore list of [uuid], a player on this server or connecting to it, and caches it. */
    suspend fun loadIgnoreList(uuid: UUID): List<IgnoreListEntry> {
        val ignoreList = chatIgnoreRpcService.findIgnoreList(uuid)
        cache.put(uuid, ignoreList)
        return ignoreList
    }

    /**
     * The ignore list of [uuid], who may be on any server: cached only for players on this server,
     * whose list this server keeps up to date; for everybody else it would go stale.
     */
    suspend fun fetchIgnoreList(uuid: UUID): List<IgnoreListEntry> {
        if (ChatPlatform.isOnline(uuid)) {
            return loadIgnoreList(uuid)
        }

        return cache.getIfPresent(uuid) ?: chatIgnoreRpcService.findIgnoreList(uuid)
    }

    /**
     * Loads the ignore list of [uuid], who is connecting, waiting at most [connectTimeout]. Never
     * throws: if the list cannot be loaded in time it is loaded in the background.
     */
    suspend fun loadOnConnect(uuid: UUID) {
        if (!tryLoad(uuid, connectTimeout)) {
            reloadInBackground(uuid)
        }
    }

    private suspend fun tryLoad(uuid: UUID, timeout: Duration): Boolean = try {
        withTimeoutOrNull(timeout) { loadIgnoreList(uuid) } != null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.atWarning().withCause(e).log("Failed to load the ignore list of %s", uuid)
        false
    }

    /** Loads the list of [uuid] in the background, retrying while they are on this server. */
    private fun reloadInBackground(uuid: UUID) {
        if (!reloading.add(uuid)) return

        ChatPlatform.launchAsync {
            try {
                repeat(RETRIES) {
                    if (tryLoad(uuid, connectTimeout)) return@launchAsync
                    delay(retryDelay)
                    if (!ChatPlatform.isOnline(uuid)) return@launchAsync
                }

                log.atWarning().log("Gave up loading the ignore list of %s", uuid)
            } finally {
                reloading.remove(uuid)
            }
        }
    }

    /**
     * Forgets the list of [uuid], who left. With [keepIfOnline], a player who is (again) on this
     * server keeps theirs: on Paper the closing connection may be an older one of the same player.
     */
    fun cleanup(uuid: UUID, keepIfOnline: Boolean = true) {
        if (keepIfOnline && ChatPlatform.isOnline(uuid)) return

        cache.invalidate(uuid)
    }
}
