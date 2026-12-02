package dev.slne.surf.core.minestom.friends.platform

import com.google.auto.service.AutoService
import dev.slne.surf.api.minestom.coroutine.MinestomDispatchers
import dev.slne.surf.api.minestom.coroutine.minestomScope
import dev.slne.surf.api.minestom.extension.ConnectionManager
import dev.slne.surf.core.api.minestom.util.asPlayerViewer
import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.core.client.friends.platform.FriendsPlatform
import java.util.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.text.Component

@AutoService(FriendsPlatform::class)
class MinestomFriendsPlatform : FriendsPlatform {
    override fun isOnline(uuid: UUID) = ConnectionManager.getOnlinePlayerByUuid(uuid) != null

    override fun viewer(uuid: UUID): PlayerViewer? = ConnectionManager.getOnlinePlayerByUuid(uuid)?.asPlayerViewer()

    override fun sendMessage(uuid: UUID, message: Component) {
        ConnectionManager.getOnlinePlayerByUuid(uuid)?.sendMessage(message)
    }

    override fun playSound(uuid: UUID, sound: Sound) {
        ConnectionManager.getOnlinePlayerByUuid(uuid)?.playSound(sound)
    }

    override fun launch(block: suspend CoroutineScope.() -> Unit): Job =
        minestomScope.launch(context = MinestomDispatchers.Main, block = block)
}
