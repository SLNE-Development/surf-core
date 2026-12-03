package dev.slne.surf.core.core.client.clan.tagcolor

import com.github.benmanes.caffeine.cache.Caffeine
import com.sksamuel.aedile.core.expireAfterWrite
import dev.slne.surf.api.core.luckperms.LuckPermsAccess
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.member.ClanMemberRole
import dev.slne.surf.core.core.common.permission.CorePermissions
import java.util.*
import kotlin.time.Duration.Companion.minutes
import net.luckperms.api.cacheddata.CachedPermissionData

object ClanTagColorEnforcer {
    private val log = logger()

    private val FOREGROUND_NODE = CorePermissions.Clan.TAG_COLOR_FOREGROUND.lowercase()
    private val BACKGROUND_NODE = CorePermissions.Clan.TAG_COLOR_BACKGROUND.lowercase()
    private val SHADOW_NODE = CorePermissions.Clan.TAG_COLOR_SHADOW.lowercase()

    private val recentlyChecked = Caffeine.newBuilder()
        .expireAfterWrite(15.minutes)
        .maximumSize(10_000)
        .build<UUID, Boolean>()

    suspend fun enforceForClanOf(playerUuid: UUID) {
        var clan: Clan? = null
        try {
            clan = SurfClanApi.findClanByPlayer(playerUuid) ?: return
            enforce(clan)
        } catch (e: Throwable) {
            // Checked again with the next member who joins, instead of only after the entry expired.
            clan?.let { recentlyChecked.invalidate(it.uuid) }
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            log.atWarning()
                .withCause(e)
                .log("Failed to check the clan tag color for player %s", playerUuid)
        }
    }

    private suspend fun enforce(clan: Clan) {
        if (recentlyChecked.asMap().putIfAbsent(clan.uuid, true) != null) return

        val current = clan.getClanTagColorOrDefault()
        if (current == Clan.DEFAULT_CLAN_TAG_COLORS) return

        val owner = clan.members.find { member -> member.role == ClanMemberRole.OWNER }
        if (owner == null) {
            log.atWarning().log("Clan %s has no owner, skipping tag color check", clan.tag)
            return
        }

        val resets = ClanTagColorPolicy.resetsFor(current, grantsOf(owner.uuid))
        if (!resets.any) return

        clan.changeClanTagColor(resets.toUpdate())

        log.atInfo().log(
            "Reset tag color of clan %s because its owner lacks the required permissions: %s",
            clan.tag,
            resets
        )
    }

    private suspend fun grantsOf(ownerUuid: UUID): ClanTagColorGrants {
        val cachedUser = LuckPermsAccess.getUser(ownerUuid)
        val user = cachedUser ?: LuckPermsAccess.loadUser(ownerUuid)

        try {
            val permissions = user.cachedData.permissionData

            return ClanTagColorGrants(
                foreground = permissions.grants(FOREGROUND_NODE),
                background = permissions.grants(BACKGROUND_NODE),
                shadow = permissions.grants(SHADOW_NODE)
            )
        } finally {
            if (cachedUser == null) {
                LuckPermsAccess.luckperms.userManager.cleanupUser(user)
            }
        }
    }

    private fun CachedPermissionData.grants(lowercasedNode: String) =
        checkPermission(lowercasedNode).asBoolean()
}
