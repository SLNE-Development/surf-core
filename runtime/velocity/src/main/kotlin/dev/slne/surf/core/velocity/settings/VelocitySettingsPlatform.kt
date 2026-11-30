package dev.slne.surf.core.velocity.settings

import com.github.shynixn.mccoroutine.velocity.launch
import com.google.auto.service.AutoService
import dev.slne.surf.core.core.client.settings.platform.SettingsPlatform
import dev.slne.surf.core.velocity.plugin
import java.util.*
import kotlinx.coroutines.CoroutineScope

@AutoService(SettingsPlatform::class)
class VelocitySettingsPlatform : SettingsPlatform {

    /** The proxy has no inventories, so there is no settings menu to open. */
    override fun openSettingsGui(playerUuid: UUID) = Unit

    override fun launchAsync(block: suspend CoroutineScope.() -> Unit) {
        plugin.container.launch {
            block()
        }
    }
}
