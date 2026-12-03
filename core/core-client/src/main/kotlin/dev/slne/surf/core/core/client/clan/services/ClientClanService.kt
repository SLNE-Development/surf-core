package dev.slne.surf.core.core.client.clan.services

import com.github.benmanes.caffeine.cache.Caffeine
import com.sksamuel.aedile.core.asLoadingCache
import com.sksamuel.aedile.core.expireAfterWrite
import dev.slne.surf.core.api.clan.clan.*
import dev.slne.surf.core.api.clan.clan.listener.*
import dev.slne.surf.core.api.clan.invite.ClanInviteResult
import dev.slne.surf.core.api.clan.member.ClanMemberAddResult
import dev.slne.surf.core.api.clan.member.ClanMemberRole
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.clan.redis.ClanCaches
import dev.slne.surf.core.core.client.clan.redis.ClanChanges
import dev.slne.surf.core.core.client.clan.rpc.clanRpcService
import dev.slne.surf.core.core.client.util.ListenerRegistry
import dev.slne.surf.core.core.common.clan.clan.AbstractClanView
import dev.slne.surf.core.core.common.clan.clan.ClanImpl
import dev.slne.surf.core.core.common.clan.clan.ClanTagRules
import dev.slne.surf.core.core.common.clan.invite.ClanInviteImpl
import dev.slne.surf.core.core.common.clan.member.ClanMemberImpl
import it.unimi.dsi.fastutil.chars.Char2BooleanOpenHashMap
import java.util.*
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Clans as seen by a client: cached in Redis and loaded from the microservice.
 */
object ClientClanService {
    private val cache = SurfCoreClient.redisApi.createSimpleSetRedisCache(
        ClanCaches.key("clans"),
        ClanImpl.serializer(),
        15.minutes,
        { it.clanID.toString() },
        ClanCacheIndexes
    )

    private val tagSuggestionBucketCache = Caffeine.newBuilder()
        .maximumSize(5_000)
        .expireAfterWrite(1.minutes)
        .asLoadingCache<String, List<String>> { bucketKey ->
            clanRpcService.findClanTagsByPrefix(bucketKey, 100)
        }

    /** Players found in no clan, so their next lookups need no RPC; see [ClanlessCache]. */
    private val clanless = ClanlessCache(ttl = 1.minutes)

    private val CLAN_LIST_CACHE_TTL = 30.seconds

    private val clanListCache = Caffeine.newBuilder()
        .maximumSize(1)
        .expireAfterWrite(CLAN_LIST_CACHE_TTL)
        .asLoadingCache<Unit, List<ClanImpl>> { clanRpcService.findClansByMemberCount().toList() }

    private val listeners = ListenerRegistry<ClanListener>()

    /** Creates the clan caches. Must run before the Redis connection is established. */
    fun init() = Unit

    fun registerListener(listener: ClanListener) {
        listeners.register(listener)
    }

    fun unregisterListener(listener: ClanListener) {
        listeners.unregister(listener)
    }

    private fun callClanCreatedListeners(clan: Clan) {
        listeners.notify<ClanCreatedListener> { it.onClanCreated(clan) }
    }

    private fun callClanDeletedListeners(clan: Clan) {
        val view = clan.view()
        listeners.notify<ClanDeletedListener> { it.onClanDeleted(view) }
    }

    private fun callClanUpdatedListeners(clan: Clan) {
        listeners.notify<ClanUpdatedListener> { it.onClanUpdated(clan) }
    }

    internal fun callClanMemberUpdatedListeners(clan: Clan, memberUuid: UUID, added: Boolean) {
        listeners.notify<ClanUpdateMemberListener> { it.onClanMemberUpdated(clan, memberUuid, added) }
    }

    suspend fun invalidateCaches() {
        cache.invalidateAll()
        clanless.clear()
        invalidateClanList()
        invalidateTagSuggestions()
    }

    /** Forgets that [players] were in no clan; called for every clan change that names them. */
    fun forgetClanless(players: Collection<UUID>) {
        clanless.forget(players)
    }

    /**
     * Drops the cached tag suggestions after a clan was created or deleted on this server, so its
     * tag is (no longer) suggested at once here; other servers catch up within a minute.
     */
    private fun invalidateTagSuggestions() {
        tagSuggestionBucketCache.underlying().synchronous().invalidateAll()
    }

    suspend fun invalidateCachedClanByMember(member: UUID) {
        cache.removeByIndex(ClanCacheIndexes.members, member)
    }

    suspend fun invalidateCachedClanByID(id: ULong) {
        cache.removeById(id.toString())
    }

    /**
     * The clan of [playerUuid]. The clan cache only holds clans, so "in no clan" is remembered
     * separately ([clanless]); otherwise every lookup of a clanless player would be an RPC.
     */
    suspend fun findClanByPlayer(playerUuid: UUID): Clan? = clanless.findOrLoad(playerUuid) {
        cache.findCachedByIndexOrLoadNullable(ClanCacheIndexes.members, playerUuid) {
            clanRpcService.findClanByMember(playerUuid)
        }
    }

    suspend fun findClanByUuid(clanUuid: UUID): Clan? {
        return cache.findCachedByIndexOrLoadNullable(ClanCacheIndexes.uuid, clanUuid) {
            clanRpcService.findClanByUuid(clanUuid)
        }
    }

    suspend fun findClanByTag(tag: String): Clan? {
        return cache.findCachedByIndexOrLoadNullable(ClanCacheIndexes.tag, tag) {
            clanRpcService.findClanByTag(normalizeTag(tag))
        }
    }

    suspend fun findClanByID(id: ULong): ClanImpl? {
        return cache.findCachedByIndexOrLoadNullable(ClanCacheIndexes.id, id) {
            clanRpcService.findClanById(id)
        }
    }

    /**
     * Every clan without its members, most active members first, for `/clan list`. Kept for
     * [CLAN_LIST_CACHE_TTL], so paging through the list (or many players opening it) costs one
     * RPC instead of one per call; clans created or deleted on this server drop it at once.
     */
    suspend fun fetchAllClansWithoutMembersSortByMemberCount(): Collection<ClanImpl> =
        clanListCache.get(Unit)

    private fun invalidateClanList() {
        clanListCache.underlying().synchronous().invalidateAll()
    }

    fun validateClanNameAndTag(name: String, tag: String): ClanValidationResult =
        validateClanName(name, tag)

    suspend fun createClan(properties: ClanCreateBuilder): ClanCreationResult {
        val nameTagValidation = validateClanNameAndTag(properties.name, properties.tag)
        if (nameTagValidation != ClanValidationResult.Valid) {
            return ClanCreationResult.InvalidTagOrName(nameTagValidation)
        }

        val result = clanRpcService.createClan(
            properties.name,
            normalizeTag(properties.tag),
            properties.owner,
            properties.tagColor?.foregroundColor,
            properties.tagColor?.backgroundColor,
            properties.tagColor?.shadowColor,
            properties.description,
            properties.discordInvite
        )

        if (result is ClanCreationResult.Success) {
            invalidateTagSuggestions()
            invalidateClanList()
            ClanChanges.publish(result.clan.members.map { it.uuid })
            callClanCreatedListeners(result.clan)
        }

        return result
    }

    suspend fun updateDescription(
        clan: ClanImpl,
        description: String?
    ): Boolean {
        val updated = clanRpcService.updateClanDescription(clan.clanID, description)

        if (updated) {
            invalidateCachedClanByID(clan.clanID)
            clan.description = description
            callClanUpdatedListeners(clan)
        }

        return updated
    }

    suspend fun updateDiscordInvite(
        clan: ClanImpl,
        discordInvite: String?
    ): Boolean {
        val updated = clanRpcService.updateClanDiscordInvite(clan.clanID, discordInvite)

        if (updated) {
            invalidateCachedClanByID(clan.clanID)
            clan.discordInvite = discordInvite
            callClanUpdatedListeners(clan)
        }

        return updated
    }

    suspend fun updateTagColor(
        clan: ClanImpl,
        update: ClanTagColorUpdate
    ): Boolean {
        val updatedTagColor = clan.clanTagColor.update(update)
        val updated = clanRpcService.updateClanTagColor(
            clan.clanID,
            updatedTagColor.foregroundColor,
            updatedTagColor.backgroundColor,
            updatedTagColor.shadowColor
        )

        if (updated) {
            invalidateCachedClanByID(clan.clanID)
            clan.clanTagColor = updatedTagColor
            ClanChanges.publish(clan.members.map { it.uuid })
            callClanUpdatedListeners(clan)
        }

        return updated
    }

    suspend fun fetchPendingInvites(clan: AbstractClanView): Set<ClanInviteImpl> {
        return ClientClanInviteService.fetchPendingInvites(clan.clanID)
    }

    suspend fun invitePlayer(
        clan: ClanImpl,
        invitee: UUID,
        invitedBy: UUID
    ): ClanInviteResult {
        return ClientClanInviteService.createInvite(clan.clanID, invitee, invitedBy)
    }

    suspend fun revokeInvite(
        clan: ClanImpl,
        playerUuid: UUID
    ): Boolean {
        return ClientClanInviteService.deleteInvite(clan.clanID, playerUuid)
    }

    suspend fun addMember(
        clan: ClanImpl,
        playerUuid: UUID,
        role: ClanMemberRole,
        addedBy: UUID?
    ): ClanMemberAddResult {
        val result = ClientClanMemberService.addMember(clan.clanID, playerUuid, role, addedBy)
        if (result is ClanMemberAddResult.Success) {
            clan.addMemberLocally(result.member as ClanMemberImpl)
            ClanChanges.publish(clan.members.map { it.uuid } + playerUuid)
            callClanMemberUpdatedListeners(clan, result.member.uuid, true)
        }

        return result
    }

    suspend fun removeMember(
        clan: ClanImpl,
        playerUuid: UUID
    ): Boolean {
        val result = ClientClanMemberService.removeMember(clan.clanID, playerUuid)
        if (result) {
            clan.removeMemberLocally(playerUuid)
            // The removed player is no longer in clan.members, but their tag has to go as well.
            ClanChanges.publish(clan.members.map { it.uuid } + playerUuid)
            callClanMemberUpdatedListeners(clan, playerUuid, false)
        }

        return result
    }

    suspend fun delete(clan: ClanImpl): Boolean {
        val deleted = clanRpcService.deleteClan(clan.clanID)

        if (deleted) {
            invalidateCachedClanByID(clan.clanID)
            for (member in clan.members) {
                invalidateCachedClanByMember(member.uuid)
            }
            invalidateTagSuggestions()
            invalidateClanList()
            ClanChanges.publish(clan.members.map { it.uuid })
            callClanDeletedListeners(clan)
        }

        return deleted
    }

    suspend fun computeTagSuggestions(
        input: String,
        limit: Int = 100
    ): Collection<String> {
        val normalized = normalizeTag(input)
        val bucketTags = tagSuggestionBucketCache.get(tagSuggestionBucketKey(normalized))

        return filterTagSuggestions(bucketTags, normalized, limit)
    }

    private fun normalizeTag(tag: String) = ClanTagRules.normalize(tag)
}

/**
 * The key of the cached tag list a normalized input is answered from: its first three characters.
 * An empty input has its own bucket (the first tags of all clans), so a tag is suggested before
 * anything was typed.
 */
internal fun tagSuggestionBucketKey(normalizedInput: String): String = normalizedInput.take(3)

/** The tags of [bucketTags] that start with [normalizedInput], at most [limit] (1..100). */
internal fun filterTagSuggestions(bucketTags: List<String>, normalizedInput: String, limit: Int): List<String> =
    bucketTags.asSequence()
        .filter { it.startsWith(normalizedInput) }
        .take(limit.coerceIn(1, 100))
        .toList()

/**
 * Checks [name] and [tag] for creating a clan. The tag is checked in the form it is stored in
 * ([ClanTagRules.normalize]): uppercasing can change its length (`ß` becomes `SS`), so checking the
 * raw input would let a tag through that is stored too long.
 */
internal fun validateClanName(name: String, tag: String): ClanValidationResult {
    if (name.length < Clan.MIN_NAME_LENGTH || name.length > Clan.MAX_NAME_LENGTH) {
        return ClanValidationResult.NameOutOfRange(Clan.MIN_NAME_LENGTH, Clan.MAX_NAME_LENGTH)
    }

    val normalizedTag = ClanTagRules.normalize(tag)
    if (normalizedTag.length < Clan.MIN_TAG_LENGTH || normalizedTag.length > Clan.MAX_TAG_LENGTH) {
        return ClanValidationResult.TagOutOfRange(Clan.MIN_TAG_LENGTH, Clan.MAX_TAG_LENGTH)
    }

    val charValidations = Char2BooleanOpenHashMap(normalizedTag.length)
    var allCharsValid = true
    for (char in normalizedTag) {
        val valid = char.isLetterOrDigit()
        charValidations[char] = valid
        allCharsValid = allCharsValid && valid
    }
    if (!allCharsValid) {
        return ClanValidationResult.InvalidTagCharacters(charValidations)
    }

    if (!ClanTagRules.isValid(normalizedTag)) {
        return ClanValidationResult.TagViolation
    }

    return ClanValidationResult.Valid
}
