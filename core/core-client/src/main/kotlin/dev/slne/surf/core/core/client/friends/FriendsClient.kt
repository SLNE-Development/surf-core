package dev.slne.surf.core.core.client.friends

import dev.slne.surf.core.api.friends.model.FriendRequest
import dev.slne.surf.core.api.friends.model.Friendship
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.friends.connection.FriendConnectionNotifier
import dev.slne.surf.core.core.client.friends.redis.listener.FriendsRedisListener
import dev.slne.surf.core.core.client.friends.rpc.friendsRpcService
import dev.slne.surf.core.core.common.coreRedisKey
import dev.slne.surf.redis.sync.list.SyncList
import java.time.OffsetDateTime
import java.util.*
import java.util.concurrent.ThreadLocalRandom
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.future.await
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * The friends state shared by every client platform: all friendships and pending friend requests,
 * synchronized through the shared surf-core Redis connection owned by [SurfCoreClient].
 *
 * Reads go through per-player views ([friendshipsOf], [sentRequestsOf], [receivedRequestsOf])
 * that are rebuilt only when the lists change, not through a copy of the whole list per call.
 *
 * The lifecycle is driven by the platform's friends feature.
 */
object FriendsClient {

    @Volatile
    lateinit var friendRequests: SyncList<FriendRequest>
        private set

    @Volatile
    lateinit var friendships: SyncList<Friendship>
        private set

    private lateinit var friendshipsByPlayer: GroupedView<Friendship, UUID>
    private lateinit var requestsBySender: GroupedView<FriendRequest, UUID>
    private lateinit var requestsByTarget: GroupedView<FriendRequest, UUID>

    /**
     * Whether this server holds the friends lists: the friends feature loaded them. Other features
     * that touch friends (chat, tab) check this, so switching friends off does not break them.
     */
    val isLoaded: Boolean
        get() = ::friendRequests.isInitialized && ::friendships.isInitialized

    /**
     * Stored rows younger than this are not added by [fetch]: the server that created them may
     * still be adding them to the list itself.
     */
    private const val IN_FLIGHT_SECONDS = 30L

    /** How many list additions [fetch] runs at the same time. */
    private const val PARALLEL_ADDS = 32

    /**
     * Registers the friends Redis components. Must run before [SurfCoreClient.connectRedis].
     */
    suspend fun load() {
        val redisApi = SurfCoreClient.redisApi

        redisApi.subscribeToEvents(FriendsRedisListener)
        redisApi.subscribeToEvents(FriendConnectionNotifier)

        friendRequests = redisApi.createSyncList<FriendRequest>(coreRedisKey("friends", "requests"))
        friendships = redisApi.createSyncList<Friendship>(coreRedisKey("friends", "friendships"))

        friendshipsByPlayer = GroupedView({ friendships.snapshot() }, { it.playerUuid })
        requestsBySender = GroupedView({ friendRequests.snapshot() }, { it.senderUuid })
        requestsByTarget = GroupedView({ friendRequests.snapshot() }, { it.targetUuid })

        friendships.addListener { friendshipsByPlayer.invalidate() }
        friendRequests.addListener {
            requestsBySender.invalidate()
            requestsByTarget.invalidate()
        }
    }

    /** The friendships of [player], seen from their side. */
    fun friendshipsOf(player: UUID): List<Friendship> {
        requireLoaded()
        return friendshipsByPlayer[player]
    }

    /** The pending requests [player] sent. */
    fun sentRequestsOf(player: UUID): List<FriendRequest> {
        requireLoaded()
        return requestsBySender[player]
    }

    /** The pending requests [player] received. */
    fun receivedRequestsOf(player: UUID): List<FriendRequest> {
        requireLoaded()
        return requestsByTarget[player]
    }

    /**
     * The proxy and servers with the friends feature switched off keep no friends lists; the
     * friends API is not available there.
     */
    private fun requireLoaded() {
        check(isLoaded) { "The friends lists are not loaded on this server (friends feature off, or a proxy)" }
    }

    /**
     * Fetches the initial state. Requires the shared connections to be connected.
     */
    suspend fun enable() {
        fetch()
    }

    /**
     * Brings the synchronized lists in line with the state stored by the microservice.
     *
     * Every server does this on startup. The lists are shared by all running servers, so they are
     * never cleared: only entries the database no longer has are removed and missing rows added
     * (see [planReconciliation]). A network-wide lock keeps two servers that start at the same time
     * from adding the same rows twice.
     */
    suspend fun fetch() {
        withReloadLock {
            reconcile(
                friendRequests,
                { friendsRpcService.findAllFriendRequests() },
                key = { it.senderUuid to it.targetUuid },
                createdAt = { it.createdAt },
            )
            reconcile(
                friendships,
                { friendsRpcService.findAllFriendships() },
                key = { it.playerUuid to it.friendUuid },
                createdAt = { it.createdAt },
            )
        }
    }

    private suspend fun <T : Any, K : Any> reconcile(
        list: SyncList<T>,
        loadStored: suspend () -> List<T>,
        key: (T) -> K,
        createdAt: (T) -> OffsetDateTime,
    ) {
        // The list first, then the database: see planReconciliation.
        val listed = list.snapshotRemote()
        invalidateViews()
        val stored = loadStored()
        val plan = planReconciliation(
            listed,
            stored,
            key,
            createdAt,
            addBefore = OffsetDateTime.now().minusSeconds(IN_FLIGHT_SECONDS),
        )

        if (plan.remove.isNotEmpty()) {
            list.removeIfAndAwait { it in plan.remove }
            invalidateViews()
        }

        if (plan.add.isEmpty()) return

        // Another server may have added some of them in the meantime.
        val listedNow = list.snapshotRemote().mapTo(HashSet(), key)
        invalidateViews()
        val semaphore = Semaphore(PARALLEL_ADDS)

        coroutineScope {
            plan.add
                .filter { key(it) !in listedNow }
                .map { async { semaphore.withPermit { list.addAndAwait(it) } } }
                .awaitAll()
        }
        invalidateViews()
    }

    private suspend fun withReloadLock(block: suspend () -> Unit) {
        val lock = SurfCoreClient.redisApi.redisson.getLock(coreRedisKey("friends", "reload-lock"))
        // Coroutines may resume on another thread, so the lock is owned by a random id instead.
        val owner = ThreadLocalRandom.current().nextLong()

        // Without a lease: Redisson's watchdog keeps the lock while this server is alive, however
        // long the reload takes, and lets it expire soon after the server dies.
        lock.lockAsync(owner).await()
        try {
            block()
        } finally {
            lock.unlockAsync(owner).await()
        }
    }

    /**
     * Adds [request] and waits until Redis has it, so a server that reacts to the event published
     * afterwards can already read it there (see [hasFriendRequestCommitted]).
     */
    suspend fun addFriendRequest(request: FriendRequest) {
        friendRequests.addAndAwait(request)
        invalidateViews()
    }

    /** Adds [friendship] and waits until Redis has it, see [addFriendRequest]. */
    suspend fun addFriendship(friendship: Friendship) {
        friendships.addAndAwait(friendship)
        invalidateViews()
    }

    /**
     * Whether the request from [senderUuid] to [targetUuid] is pending. The local view of the
     * synchronized list may lag behind a request that another server just created (the event about
     * it can arrive first), so a miss is checked against Redis, which also refreshes the local view.
     */
    suspend fun hasFriendRequestCommitted(senderUuid: UUID, targetUuid: UUID): Boolean =
        presentLocallyOrRemotely(friendRequests) { it.isFrom(senderUuid, targetUuid) }

    /** Whether [playerUuid] is friends with [friendUuid], checked like [hasFriendRequestCommitted]. */
    suspend fun hasFriendshipCommitted(playerUuid: UUID, friendUuid: UUID): Boolean =
        presentLocallyOrRemotely(friendships) { it.playerUuid == playerUuid && it.friendUuid == friendUuid }

    private suspend fun <T : Any> presentLocallyOrRemotely(list: SyncList<T>, predicate: (T) -> Boolean): Boolean {
        if (list.snapshot().any(predicate)) return true

        val remote = list.snapshotRemote().any(predicate)
        // snapshotRemote may have replaced the local view without telling the list's listeners.
        invalidateViews()
        return remote
    }

    /**
     * Marks the per-player views outdated. Called after every change this server makes and after
     * every Redis read that may replace the local view, so this server never depends on surf-redis
     * reporting its own changes to the list listeners.
     */
    private fun invalidateViews() {
        friendshipsByPlayer.invalidate()
        requestsBySender.invalidate()
        requestsByTarget.invalidate()
    }

    /** Removes the pending request from [senderUuid] to [targetUuid] from the synchronized list. */
    suspend fun removeFriendRequest(senderUuid: UUID, targetUuid: UUID) {
        friendRequests.removeIfAndAwait { it.isFrom(senderUuid, targetUuid) }
        invalidateViews()
    }

    /** Removes the pending requests between [playerA] and [playerB] in both directions. */
    fun removeFriendRequestsBetween(playerA: UUID, playerB: UUID) {
        friendRequests.removeIf { it.isFrom(playerA, playerB) || it.isFrom(playerB, playerA) }
        invalidateViews()
    }

    /** Removes the friendship between [playerA] and [playerB] in both directions. */
    suspend fun removeFriendshipsBetween(playerA: UUID, playerB: UUID) {
        friendships.removeIfAndAwait {
            (it.playerUuid == playerA && it.friendUuid == playerB) ||
                    (it.playerUuid == playerB && it.friendUuid == playerA)
        }
        invalidateViews()
    }

    private fun FriendRequest.isFrom(sender: UUID, target: UUID) =
        senderUuid == sender && targetUuid == target
}
