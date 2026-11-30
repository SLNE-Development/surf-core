package dev.slne.surf.core.minestom.settings

import com.google.auto.service.AutoService
import dev.slne.surf.api.minestom.coroutine.minestomAsyncScope
import dev.slne.surf.api.minestom.extension.ConnectionManager
import dev.slne.surf.core.core.client.settings.platform.SettingsPlatform
import dev.slne.surf.core.minestom.settings.menu.openSettingsMenu
import java.util.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import net.kyori.adventure.util.Services

@AutoService(SettingsPlatform::class)
class MinestomSettingsPlatform : SettingsPlatform, Services.Fallback {
    override fun openSettingsGui(playerUuid: UUID) {
        ConnectionManager.getOnlinePlayerByUuid(playerUuid)?.openSettingsMenu()
    }

    override fun launchAsync(block: suspend CoroutineScope.() -> Unit) {
        minestomAsyncScope.launch { block() }
    }
}
