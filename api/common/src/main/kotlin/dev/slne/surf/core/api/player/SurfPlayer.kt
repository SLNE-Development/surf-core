package dev.slne.surf.core.api.player

import dev.slne.surf.core.api.chat.ChatCapability
import dev.slne.surf.core.api.clan.ClanCapability
import dev.slne.surf.core.api.connection.ConnectionCapability
import dev.slne.surf.core.api.contentcreator.ContentCreatorCapability
import dev.slne.surf.core.api.friends.FriendsCapability
import dev.slne.surf.core.api.minimap.MinimapCapability
import dev.slne.surf.core.api.nametag.NametagCapability
import dev.slne.surf.core.api.player.serializer.SurfPlayerSerializer
import dev.slne.surf.core.api.playtime.PlaytimeCapability
import dev.slne.surf.core.api.profile.ProfileCapability
import dev.slne.surf.core.api.queue.QueueCapability
import dev.slne.surf.core.api.settings.SettingsCapability
import dev.slne.surf.core.api.tab.TabCapability
import dev.slne.surf.core.api.transaction.TransactionCapability
import dev.slne.surf.core.api.vanish.VanishCapability
import java.util.*
import kotlinx.serialization.Serializable

/**
 * A player of the network, online or offline, seen through every surf-core feature.
 *
 * This is a value class around the player's [uuid]: it holds no state and is never cached, so two
 * instances with the same uuid are equal. Used directly it is the bare `UUID` at runtime; inside
 * collections (`List<SurfPlayer>`), as a nullable `SurfPlayer?` or through a capability interface
 * it is boxed like any small object. Any uuid makes a `SurfPlayer`; [hasPlayedBefore] tells whether
 * the network knows the player. Everything about the player is read through its capabilities when
 * it is asked for:
 *
 * - [PresenceCapability]: whether and where the player is online right now (non-suspending, from
 *   the network's shared session map), sending messages and transfers;
 * - [HistoryCapability]: first/last seen and name, IP and skin history (suspending, from the
 *   microservice);
 * - one capability per feature (chat, clan, friends, settings, vanish, …).
 *
 * ```kotlin
 * val player = SurfCoreApi.player(uuid)
 * if (player.isOnline) player.sendText(text)
 * player.clan()
 * player.firstSeen()
 * ```
 *
 * **Compatibility.** `SurfPlayer` stays a value class (decided for 3.x, see `docs/api-conventions.md`,
 * "`SurfPlayer` is a value class"): functions taking or returning it have mangled JVM names and
 * are meant for Kotlin, not Java. Capability members become members of `SurfPlayer`, so a new member
 * silently wins over a plugin's extension function of the same name; capability members are
 * therefore named after their feature (`clanInvites()`, `playtimeSession()`), and plugins should
 * give their own extensions on `SurfPlayer` a plugin-specific name.
 *
 * Obtain players with [dev.slne.surf.core.api.SurfCoreApi.player],
 * [dev.slne.surf.core.api.SurfCoreApi.onlinePlayers] or the platform helpers
 * (`Player.surfPlayer`).
 */
@JvmInline
@Serializable(with = SurfPlayerSerializer::class)
public value class SurfPlayer(override val uuid: UUID) :
    PresenceCapability,
    HistoryCapability,
    ChatCapability,
    ClanCapability,
    ConnectionCapability,
    ContentCreatorCapability,
    FriendsCapability,
    MinimapCapability,
    NametagCapability,
    PlaytimeCapability,
    ProfileCapability,
    QueueCapability,
    SettingsCapability,
    TabCapability,
    TransactionCapability,
    VanishCapability {

    override fun toString(): String = "SurfPlayer($uuid)"
}
