package dev.slne.surf.core.velocity.transaction

import com.github.shynixn.mccoroutine.velocity.launch
import com.google.auto.service.AutoService
import dev.slne.surf.core.core.client.transaction.platform.TransactionPlatform
import dev.slne.surf.core.velocity.plugin
import java.util.*
import net.kyori.adventure.audience.Audience

@AutoService(TransactionPlatform::class)
class VelocityTransactionPlatform : TransactionPlatform {

    override fun withOnlinePlayer(uuid: UUID, block: suspend (Audience) -> Unit) {
        val player = plugin.proxy.getPlayer(uuid).orElse(null) ?: return

        plugin.container.launch { block(player) }
    }
}
