package dev.slne.surf.core.paper.essentials.util.world

import io.canvasmc.canvas.WorldUnloadResult
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import org.bukkit.Bukkit
import org.bukkit.World

@Suppress("SuspendCoroutineLacksCancellationGuarantees")
suspend fun World.unloadCanvasWorld(save: Boolean = true): WorldUnloadResult =
    suspendCoroutine { cont ->
        Bukkit.getServer().unloadWorldAsync(this, save) {
            cont.resume(it)
        }
    }