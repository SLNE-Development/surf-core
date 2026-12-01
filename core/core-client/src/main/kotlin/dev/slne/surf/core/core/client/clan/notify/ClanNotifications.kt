package dev.slne.surf.core.core.client.clan.notify

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.member.ClanMemberRole
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.clan.components.ClanComponents
import dev.slne.surf.core.core.client.clan.components.render
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.common.clan.clan.ClanImpl
import dev.slne.surf.redis.event.RedisEvent
import java.util.*
import kotlinx.serialization.Serializable
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent

/**
 * A clan message for [receivers], wherever they are on the network. The proxy hosting a receiver
 * renders [key] in that receiver's language (`ClanMessageListener` of the Velocity plugin):
 *
 * - [texts] are plain placeholder values (names),
 * - [roles] are rendered as the translated role name in the role's colour,
 * - [clan] fills `{clan}` with the clan's name and its information on hover (only the name once
 *   the clan no longer exists),
 * - [inviteTag] fills `{accept}` and `{deny}` with the buttons answering an invitation to the clan
 *   with that tag.
 */
@Serializable
data class ClanMessageRedisEvent(
    val receivers: List<SerializableUUID>,
    val key: String,
    val texts: Map<String, String> = emptyMap(),
    val roles: Map<String, ClanMemberRole> = emptyMap(),
    val clan: ClanReference? = null,
    val inviteTag: String? = null,
) : RedisEvent()

/** A clan named in a [ClanMessageRedisEvent]. */
@Serializable
data class ClanReference(val uuid: SerializableUUID, val name: String)

/**
 * Sends translated clan messages to players anywhere on the network, each in their own language.
 */
object ClanNotifications {

    /** Sends [key] to [receivers]; see [ClanMessageRedisEvent] for the placeholders. */
    suspend fun send(
        receivers: Collection<UUID>,
        key: String,
        texts: Map<String, String> = emptyMap(),
        roles: Map<String, ClanMemberRole> = emptyMap(),
        clan: Clan? = null,
        inviteTag: String? = null,
    ) {
        if (receivers.isEmpty()) return

        val event = ClanMessageRedisEvent(
            receivers.distinct(),
            key,
            texts,
            roles,
            clan?.let { ClanReference(it.uuid, it.name) },
            inviteTag,
        )

        SurfCoreClient.redisApi.publishEvent(event).await()
    }

    /** Sends [key] to every member of [clan]. */
    suspend fun broadcast(
        clan: Clan,
        key: String,
        texts: Map<String, String> = emptyMap(),
        roles: Map<String, ClanMemberRole> = emptyMap(),
        withClan: Boolean = false,
    ) = send(clan.members.map { it.uuid }, key, texts, roles, clan.takeIf { withClan })

    /** The message of [event] in [language]. */
    suspend fun render(event: ClanMessageRedisEvent, language: String): Component {
        val placeholders = mutableListOf<Pair<String, Any?>>()

        event.texts.forEach { (name, value) -> placeholders += name to value }
        event.roles.forEach { (name, role) -> placeholders += name to role.render(language) }
        event.clan?.let { placeholders += "clan" to renderClan(it, language) }
        event.inviteTag?.let { tag ->
            placeholders += "accept" to button(language, "clan.invite.accept-button", "clan.invite.accept-hover", "/clan accept $tag")
            placeholders += "deny" to button(language, "clan.invite.deny-button", "clan.invite.deny-hover", "/clan deny $tag")
        }

        return SurfTranslations.translate(language, event.key, *placeholders.toTypedArray())
    }

    private suspend fun renderClan(reference: ClanReference, language: String): Component {
        val clan = SurfClanApi.findClanByUuid(reference.uuid) as? ClanImpl
            ?: return buildText { variableValue(reference.name) }

        return ClanComponents.renderClanInformationHover(clan, language)
    }

    private fun button(language: String, buttonKey: String, hoverKey: String, command: String) =
        SurfTranslations.translate(language, buttonKey)
            .hoverEvent(SurfTranslations.translate(language, hoverKey))
            .clickEvent(ClickEvent.runCommand(command))
}
