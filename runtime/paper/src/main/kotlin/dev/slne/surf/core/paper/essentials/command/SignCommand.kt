package dev.slne.surf.core.paper.essentials.command

import com.github.benmanes.caffeine.cache.Caffeine
import com.sksamuel.aedile.core.expireAfterWrite
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.greedyStringArgument
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.service.SignService
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import java.util.*
import kotlin.time.Duration.Companion.minutes
import net.luckperms.api.LuckPermsProvider

private const val MAX_TEXT_LENGTH = 50

private val cooldown = Caffeine.newBuilder().expireAfterWrite(30.minutes).build<UUID, Unit>()

fun signCommand() = commandTree("sign") {
    withPermission(EssentialsPermissionRegistry.SIGN_COMMAND)
    greedyStringArgument("text", optional = true) {
        playerExecutor { player, args ->
            val text: String? by args
            val item = player.inventory.itemInMainHand

            if (item.isEmpty) {
                player.sendText {
                    appendErrorPrefix()
                    error("Du musst ein Item in der Hand halten.")
                }
                return@playerExecutor
            }

            val textLength = text?.length ?: 0
            if (textLength > MAX_TEXT_LENGTH
                && !player.hasPermission(EssentialsPermissionRegistry.SIGN_COMMAND_BYPASS_LENGTH)
            ) {
                player.sendText {
                    appendErrorPrefix()
                    error("Der Text darf maximal ")
                    variableValue(MAX_TEXT_LENGTH.toString())
                    error(" Zeichen lang sein (aktuell: ")
                    variableValue(textLength.toString())
                    error(").")
                }
                return@playerExecutor
            }

            if (cooldown.getIfPresent(player.uniqueId) != null && !player.hasPermission(
                    EssentialsPermissionRegistry.SIGN_COMMAND_BYPASS
                )
            ) {
                player.sendText {
                    appendErrorPrefix()
                    error("Du kannst nur alle 30 Minuten ein Item signieren.")
                }
                return@playerExecutor
            }

            val prefix =
                LuckPermsProvider.get().userManager.getUser(player.uniqueId)?.cachedData?.metaData?.prefix
                    ?: ""

            SignService.sign(item, "$prefix${player.name}", text)

            player.sendText {
                appendSuccessPrefix()
                success("Das Item wurde signiert.")
            }

            cooldown.put(player.uniqueId, Unit)
        }
    }
}