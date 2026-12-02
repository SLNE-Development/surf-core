package dev.slne.surf.core.paper.transaction

import com.github.shynixn.mccoroutine.folia.entityDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import com.google.auto.service.AutoService
import dev.slne.surf.api.paper.extensions.server
import dev.slne.surf.core.core.client.transaction.platform.TransactionPlatform
import dev.slne.surf.core.paper.plugin
import java.util.UUID
import net.kyori.adventure.audience.Audience

@AutoService(TransactionPlatform::class)
class PaperTransactionPlatform : TransactionPlatform {

    override fun withOnlinePlayer(uuid: UUID, block: suspend (Audience) -> Unit) {
        val player = server.getPlayer(uuid) ?: return

        plugin.launch(plugin.entityDispatcher(player)) { block(player) }
    }
}
