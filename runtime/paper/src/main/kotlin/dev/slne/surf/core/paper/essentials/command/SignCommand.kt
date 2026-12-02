package dev.slne.surf.core.paper.essentials.command

import com.github.benmanes.caffeine.cache.Caffeine
import com.sksamuel.aedile.core.expireAfterWrite
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.greedyStringArgument
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.service.SignService
import java.util.*
import kotlin.time.Duration.Companion.minutes
import net.luckperms.api.LuckPermsProvider

private const val MAX_TEXT_LENGTH = 50

private val cooldown = Caffeine.newBuilder().expireAfterWrite(30.minutes).build<UUID, Unit>()

fun signCommand() = commandTree("sign") {
    withPermission(CorePermissions.Essentials.SIGN_COMMAND)
    greedyStringArgument("text", optional = true) {
        playerExecutor { player, args ->
            val text: String? by args
            val item = player.inventory.itemInMainHand

            if (item.isEmpty) {
                player.sendTranslated("essentials.common.no-item-in-hand")
                return@playerExecutor
            }

            val textLength = text?.length ?: 0
            if (textLength > MAX_TEXT_LENGTH
                && !player.hasPermission(CorePermissions.Essentials.SIGN_COMMAND_BYPASS_LENGTH)
            ) {
                player.sendTranslated("essentials.sign.too-long", "max" to MAX_TEXT_LENGTH, "length" to textLength)
                return@playerExecutor
            }

            if (cooldown.getIfPresent(player.uniqueId) != null && !player.hasPermission(
                    CorePermissions.Essentials.SIGN_COMMAND_BYPASS
                )
            ) {
                player.sendTranslated("essentials.sign.cooldown")
                return@playerExecutor
            }

            val prefix =
                LuckPermsProvider.get().userManager.getUser(player.uniqueId)?.cachedData?.metaData?.prefix
                    ?: ""

            SignService.sign(item, "$prefix${player.name}", text)

            player.sendTranslated("essentials.sign.signed")

            cooldown.put(player.uniqueId, Unit)
        }
    }
}
