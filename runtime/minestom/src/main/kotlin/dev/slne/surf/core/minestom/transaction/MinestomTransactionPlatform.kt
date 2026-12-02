package dev.slne.surf.core.minestom.transaction

import com.google.auto.service.AutoService
import dev.slne.surf.api.minestom.coroutine.minestomAsyncScope
import dev.slne.surf.api.minestom.extension.ConnectionManager
import dev.slne.surf.core.core.client.transaction.platform.TransactionPlatform
import java.util.*
import kotlinx.coroutines.launch
import net.kyori.adventure.audience.Audience

@AutoService(TransactionPlatform::class)
class MinestomTransactionPlatform : TransactionPlatform {

    override fun withOnlinePlayer(uuid: UUID, block: suspend (Audience) -> Unit) {
        val player = ConnectionManager.getOnlinePlayerByUuid(uuid) ?: return

        minestomAsyncScope.launch { block(player) }
    }
}
