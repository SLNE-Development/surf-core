package dev.slne.surf.core.core.client.settings.platform

import dev.slne.surf.api.core.util.requiredService
import java.util.*
import kotlinx.coroutines.CoroutineScope

private val platform = requiredService<SettingsPlatform>()

interface SettingsPlatform {
    fun openSettingsGui(playerUuid: UUID)
    fun launchAsync(block: suspend CoroutineScope.() -> Unit)

    companion object : SettingsPlatform by platform
}
