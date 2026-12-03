package dev.slne.surf.core.paper.settings

import dev.slne.surf.core.paper.coroutine.launchIo
import com.google.auto.service.AutoService
import dev.slne.surf.core.core.client.settings.platform.SettingsPlatform
import dev.slne.surf.core.paper.plugin
import dev.slne.surf.core.paper.settings.menu.openSettingsMenu
import java.util.*
import kotlinx.coroutines.CoroutineScope
import net.kyori.adventure.util.Services
import org.bukkit.Bukkit

@AutoService(SettingsPlatform::class)
class PaperSettingsPlatform : SettingsPlatform, Services.Fallback {
    override fun openSettingsGui(playerUuid: UUID) {
        Bukkit.getPlayer(playerUuid)?.openSettingsMenu()
    }

    override fun launchAsync(block: suspend CoroutineScope.() -> Unit) {
        plugin.launchIo { block() }
    }
}
