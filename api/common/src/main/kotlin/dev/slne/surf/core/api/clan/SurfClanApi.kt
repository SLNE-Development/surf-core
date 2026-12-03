package dev.slne.surf.core.api.clan

import dev.slne.surf.core.api.feature.requiredFeatureService
import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.clan.ClanCreateBuilder
import dev.slne.surf.core.api.clan.clan.ClanCreationResult
import dev.slne.surf.core.api.clan.clan.ClanValidationResult
import dev.slne.surf.core.api.clan.clan.listener.ClanListener
import dev.slne.surf.core.api.clan.invite.ClanInvite
import dev.slne.surf.core.api.clan.member.ClanMember
import dev.slne.surf.core.api.clan.member.listener.ClanMemberListener
import java.util.*

private val instance = requiredFeatureService<SurfClanApi>("clan")

/**
 * Entry point to clans, their members and invites.
 *
 * Everything about a single player is also available through [ClanCapability].
 */
interface SurfClanApi {

    /**
     * Registers [listener] to receive clan events.
     *
     * The events are fired on the server that made the change (through this API or a clan command)
     * only; other servers are not notified. Joining by accepting an invite fires
     * [dev.slne.surf.core.api.clan.clan.listener.ClanUpdateMemberListener] like adding a member.
     */
    fun registerListener(listener: ClanListener)

    /** Unregisters a [listener] registered with [registerListener]. */
    fun unregisterListener(listener: ClanListener)

    /** Registers [listener] to receive clan member events, fired on the server that made the change only. */
    fun registerListener(listener: ClanMemberListener)

    /** Unregisters a [listener] registered with [registerListener]. */
    fun unregisterListener(listener: ClanMemberListener)

    /** The clan the player identified by [uuid] is a member of, or `null`. */
    suspend fun findClanByPlayer(uuid: UUID): Clan?

    /** The clan with the unique id [clanUuid], or `null`. */
    suspend fun findClanByUuid(clanUuid: UUID): Clan?

    /** The clan with the tag [tag], or `null`. */
    suspend fun findClanByTag(tag: String): Clan?

    /** Validates a clan [name] and [tag] against the rules a new clan must follow. */
    fun validateClanNameAndTag(name: String, tag: String): ClanValidationResult

    /**
     * Creates a clan called [name] with the tag [tag], owned by [owner].
     *
     * ```kotlin
     * val result = SurfClanApi.createClan("Warriors", "WAR", ownerUuid) {
     *     description("A clan for warriors")
     * }
     * ```
     */
    suspend fun createClan(
        owner: UUID,
        name: String,
        tag: String,
        additional: ClanCreateBuilder.() -> Unit = {}
    ): ClanCreationResult

    /** The clan membership of the player identified by [uuid], or `null`. */
    suspend fun findClanMember(uuid: UUID): ClanMember?

    /** The clan membership of the player called [name], or `null`. */
    suspend fun findClanMemberByName(name: String): ClanMember?

    /** The pending clan invites the player identified by [uuid] received. */
    suspend fun findClanInvites(uuid: UUID): List<ClanInvite>

    /** The pending invite of the clan called [clanName] to the player identified by [uuid]. */
    suspend fun findClanInvite(uuid: UUID, clanName: String): ClanInvite?

    companion object : SurfClanApi by instance {
        val INSTANCE: SurfClanApi get() = instance
    }
}
