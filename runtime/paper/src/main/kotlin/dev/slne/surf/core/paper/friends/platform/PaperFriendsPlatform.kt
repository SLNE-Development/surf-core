package dev.slne.surf.core.paper.friends.platform

import com.github.shynixn.mccoroutine.folia.globalRegionDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import com.google.auto.service.AutoService
import dev.slne.surf.core.core.client.friends.platform.FriendsPlatform
import dev.slne.surf.core.core.client.vanish.CommandViewer
import dev.slne.surf.core.paper.command.asViewer
import dev.slne.surf.core.paper.plugin
import java.util.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit

@AutoService(FriendsPlatform::class)
class PaperFriendsPlatform : FriendsPlatform {
    override fun isOnline(uuid: UUID) = Bukkit.getPlayer(uuid) != null

    override fun viewer(uuid: UUID): CommandViewer? = Bukkit.getPlayer(uuid)?.asViewer()

    override fun sendMessage(uuid: UUID, message: Component) {
        Bukkit.getPlayer(uuid)?.sendMessage(message)
    }

    override fun playSound(uuid: UUID, sound: Sound) {
        Bukkit.getPlayer(uuid)?.playSound(sound)
    }

    override fun launch(block: suspend CoroutineScope.() -> Unit): Job =
        plugin.launch(context = plugin.globalRegionDispatcher, block = block)
}
