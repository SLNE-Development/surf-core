package dev.slne.surf.core.paper.bitmap

import com.github.shynixn.mccoroutine.folia.SuspendingJavaPlugin
import dev.slne.surf.core.paper.bitmap.command.lettergenCommand
import org.bukkit.plugin.java.JavaPlugin

class BitmapPaperPlugin : SuspendingJavaPlugin() {
    override suspend fun onEnableAsync() {
        lettergenCommand()
    }
}

val plugin get() = JavaPlugin.getPlugin(BitmapPaperPlugin::class.java)