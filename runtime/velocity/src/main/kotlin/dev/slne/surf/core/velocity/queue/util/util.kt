package dev.slne.surf.core.velocity.queue.util

import dev.slne.surf.core.velocity.plugin
import java.util.*
import kotlin.jvm.optionals.getOrNull

fun UUID.toVelocityPlayer() = plugin.proxy.getPlayer(this).getOrNull()
